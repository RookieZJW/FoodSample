"""留样柜与格位全功能回归测试。
重点回归：到期销毁释放格位后 current_sample_code 必须清空，避免空闲格显示历史留样。
运行：python docs/test_cabinet_slots.py（需后端运行在 127.0.0.1:8080）
"""
import json
import urllib.request
import urllib.error
from datetime import datetime

BASE = "http://127.0.0.1:8080"
passed = []


def call(path, method="GET", body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    if data is not None:
        req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            return resp.status, json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode())


def login(user, pwd):
    code, res = call("/api/auth/login", "POST", {"username": user, "password": pwd})
    assert code == 200 and res["code"] == 0, f"登录失败：{user} {res}"
    return res["data"]["token"]


def main():
    admin = login("admin", "admin123")
    manager = login("manager", "123456")
    safety = login("safety", "123456")
    sampler = login("sampler", "123456")
    inspector = login("inspector", "123456")

    # 1. 柜体与格位状态一致性（核心回归断言）
    _, cabinets = call("/api/meta/cabinets", token=admin)
    _, slots = call("/api/meta/slots", token=admin)
    _, samples = call("/api/samples", token=admin)
    _, summary = call("/api/dashboard/summary", token=admin)
    assert len(cabinets["data"]) >= 3 and len(slots["data"]) >= 16
    broken = [s for s in slots["data"] if s["status"] != "OCCUPIED" and s["currentSampleCode"]]
    assert not broken, f"空闲/停用格残留留样码：{broken}"
    by_code = {x["sampleCode"]: x for x in samples["data"]}
    occupied = [s for s in slots["data"] if s["status"] == "OCCUPIED"]
    for s in occupied:
        rec = by_code.get(s["currentSampleCode"])
        assert rec is not None, f"占用格 {s['code']} 的留样码不存在：{s['currentSampleCode']}"
        assert rec["status"] not in ("DESTROYED", "REJECTED"), f"占用格 {s['code']} 关联已销毁留样"
    print(f"[PASS] 柜位状态一致性：{len(cabinets['data'])} 柜 {len(slots['data'])} 格，"
          f"占用 {len(occupied)}，空闲无残留留样码")
    passed.append("柜位状态一致性")

    # 2. 口径对齐：柜位占用 = 当日应留已留 + 往日未销毁留样
    _, exp = call("/api/expectations", token=admin)
    today_sampled = sum(1 for e in exp["data"] if e["sampled"])
    active = [r for r in samples["data"] if r["status"] not in ("DESTROYED", "REJECTED")]
    today = datetime.now().date().isoformat()
    prior_active = sum(1 for r in active if r["mealDate"] != today)
    assert len(occupied) == len(active), f"占用格与未销毁留样数不一致：{len(occupied)} vs {len(active)}"
    assert len(occupied) == today_sampled + prior_active, \
        f"柜位占用与应留口径未对齐：{len(occupied)} != {today_sampled} + {prior_active}"
    print(f"[PASS] 口径对齐：在柜 {len(occupied)} = 当日应留已留 {today_sampled} + 往日在柜 {prior_active}")
    passed.append("柜位与应留口径对齐")

    # 3. 柜体实时温度与看板对齐
    temps = {t["cabinetId"]: t for t in summary["data"]["cabinetTemps"]}
    assert all(c["id"] in temps for c in cabinets["data"])
    print("[PASS] 柜体实时温度：与看板 cabinetTemps 一致")
    passed.append("柜体实时温度")

    # 3. 重演截图场景：到期销毁后格位释放且留样码清空
    expired = [r for r in samples["data"]
               if r["status"] in ("EXPIRED", "IN_CABINET")
               and r["expireAt"] and datetime.fromisoformat(r["expireAt"]) <= datetime.now()
               and r["slotId"]]
    if not expired:
        # 启动后的超期扫描任务可能已将超期留样置为 EXPIRED，这里按「未销毁且已到期」兜底筛选
        expired = [r for r in samples["data"]
                   if r["status"] in ("EXPIRED", "IN_CABINET")
                   and r["expireAt"] and datetime.fromisoformat(r["expireAt"]) <= datetime.now()
                   and r["slotId"]]
    assert expired, "演示库中没有可销毁的超期样本"
    target = expired[0]
    slot_id = target["slotId"]
    code, res = call(f"/api/samples/{target['sampleCode']}/destroy", "POST", {}, safety)
    assert code == 200 and res["data"]["status"] == "DESTROYED", f"销毁失败：{code} {res}"
    _, after = call("/api/meta/slots", token=admin)
    slot = next(s for s in after["data"] if s["id"] == slot_id)
    assert slot["status"] == "EMPTY" and slot["currentSampleCode"] is None, \
        f"销毁后格位未彻底释放：{slot}"
    print(f"[PASS] 到期销毁彻底释放格位：{slot['code']} → EMPTY，currentSampleCode 已清空")
    passed.append("销毁释放格位清码")

    # 4. 占用格禁止改码、停用、删除
    _, slots = call("/api/meta/slots", token=admin)
    occ = next(s for s in slots["data"] if s["status"] == "OCCUPIED")
    code, res = call(f"/api/meta/slots/{occ['id']}", "PUT",
                     {"cabinetId": occ["cabinetId"], "code": "OCC-CHANGE"}, manager)
    assert code == 409, f"占用格改码未拦截：{code} {res}"
    code, res = call(f"/api/meta/slots/{occ['id']}/status", "PATCH", {"status": "DISABLED"}, manager)
    assert code == 409, f"占用格停用未拦截：{code} {res}"
    code, res = call(f"/api/meta/slots/{occ['id']}", "DELETE", token=manager)
    assert code == 409, f"占用格删除未拦截：{code} {res}"
    print(f"[PASS] 占用格保护：{occ['code']} 改码/停用/删除均返回 409")
    passed.append("占用格保护")

    # 5. 空闲格新增、改码、停用、启用、删除全周期
    code, res = call("/api/meta/slots", "POST", {"cabinetId": 1, "code": "TEST01"}, manager)
    assert code == 200 and res["data"]["id"], f"新增格位失败：{code} {res}"
    sid = res["data"]["id"]
    code, res = call(f"/api/meta/slots/{sid}", "PUT", {"cabinetId": 1, "code": "TEST02"}, manager)
    assert code == 200 and res["data"]["code"] == "TEST02"
    code, res = call(f"/api/meta/slots/{sid}/status", "PATCH", {"status": "DISABLED"}, manager)
    assert code == 200 and res["data"]["status"] == "DISABLED"
    code, res = call(f"/api/meta/slots/{sid}/status", "PATCH", {"status": "ACTIVE"}, manager)
    assert code == 200 and res["data"]["status"] == "EMPTY"
    code, res = call(f"/api/meta/slots/{sid}", "DELETE", token=manager)
    assert code == 200
    print("[PASS] 格位全生命周期：新增/改码/停用/启用/删除")
    passed.append("格位全生命周期")

    # 6. 批量生成格位与回收（管理员可操作任意餐厅；餐厅经理仅限本餐厅专柜）
    # 枫林餐厅（cabinetId=2）属于餐厅 2，经理（餐厅 1）不得跨店回收，应由枫林经理操作
    manager2 = login("manager2", "123456")
    code, res = call("/api/meta/slots/generate", "POST",
                     {"cabinetId": 2, "prefix": "T", "startNo": 1, "count": 2}, admin)
    assert code == 200 and len(res["data"]) == 2, f"批量生成失败：{code} {res}"
    code, forbid = call(f"/api/meta/slots/{res['data'][0]['id']}", "DELETE", token=manager)
    assert code == 403 and "无权" in forbid["message"], f"跨餐厅回收未被拦截：{code} {forbid}"
    for slot in res["data"]:
        code, _ = call(f"/api/meta/slots/{slot['id']}", "DELETE", token=manager2)
        assert code == 200, f"本餐厅（枫林）经理回收失败：{code}"
    print("[PASS] 批量生成格位与逐个回收（跨餐厅回收返回 403）")
    passed.append("格位批量生成")

    # 7. 专柜新增、编辑、启停与删除
    code, res = call("/api/meta/cabinets", "POST",
                     {"code": "CAB-TEST", "name": "测试专柜", "canteenId": 1,
                      "location": "测试位置", "minTemp": 0, "maxTemp": 8}, manager)
    assert code == 200 and res["data"]["id"], f"新增专柜失败：{code} {res}"
    cid = res["data"]["id"]
    code, res = call(f"/api/meta/cabinets/{cid}", "PUT",
                     {"code": "CAB-TEST", "name": "测试专柜-已改", "canteenId": 1,
                      "location": "测试位置", "minTemp": 0, "maxTemp": 8}, manager)
    assert code == 200 and res["data"]["name"] == "测试专柜-已改"
    code, res = call(f"/api/meta/cabinets/{cid}/status", "PATCH", {"status": "DISABLED"}, manager)
    assert code == 200
    code, res = call(f"/api/meta/cabinets/{cid}/status", "PATCH", {"status": "ACTIVE"}, manager)
    assert code == 200
    code, res = call(f"/api/meta/cabinets/{cid}", "DELETE", token=manager)
    assert code == 200
    print("[PASS] 专柜全生命周期：新增/编辑/启停/删除")
    passed.append("专柜全生命周期")

    # 8. 专柜引用完整性拦截
    code, res = call("/api/meta/cabinets/1", "DELETE", token=manager)
    assert code == 409 and "停用" in res["message"], f"专柜引用拦截失败：{code} {res}"
    print(f"[PASS] 专柜引用完整性拦截：{res['message']}")
    passed.append("专柜引用拦截")

    # 9. 权限边界
    code, res = call("/api/meta/slots", "POST", {"cabinetId": 1, "code": "NOPE"}, sampler)
    assert code == 403 and "无权" in res["message"]
    code, res = call("/api/meta/cabinets/1/status", "PATCH", {"status": "DISABLED"}, inspector)
    assert code == 403 and "无权" in res["message"]
    print("[PASS] 柜位权限边界：留样员/监管只读均返回 403")
    passed.append("柜位权限边界")

    # 10. 哈希链完整性
    _, audit = call("/api/audit/verify", token=admin)
    assert audit["data"]["valid"] is True
    print(f"[PASS] 哈希链完整：共 {audit['data']['total']} 条审计日志")
    passed.append("哈希链校验")

    print(f"\n共通过 {len(passed)} 项测试：" + "、".join(passed))


if __name__ == "__main__":
    main()
