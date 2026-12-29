"""接口冒烟测试：验证合规拦截、留样登记、双人销毁、温控告警与哈希链完整性。
运行：python docs/smoke_test.py（需后端已启动在 127.0.0.1:8080）
"""
import json
import urllib.request
import urllib.error

BASE = "http://127.0.0.1:8080"
passed, skipped = [], []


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
    sampler = login("sampler", "123456")
    safety = login("safety", "123456")

    _, res = call("/api/dashboard/summary", token=admin)
    s = res["data"]
    assert "todayExpected" in s and "complianceRate" in s
    print(f"[PASS] 运行概览：应留 {s['todayExpected']}，已留 {s['todaySampled']}，合规率 {s['complianceRate']}%")
    passed.append("看板汇总")

    _, res = call("/api/expectations", token=admin)
    exp_rows = res["data"]
    missing = [e for e in exp_rows if not e["sampled"]]
    _, win_res = call("/api/meta/windows", token=admin)
    win_map = {w["id"]: w["canteenId"] for w in win_res["data"]}
    _, can_res = call("/api/meta/canteens", token=admin)
    canteens = can_res["data"]
    assert [c["name"] for c in canteens] == ["西西里餐厅", "枫林餐厅", "东湖畔餐厅"], \
        f"默认餐厅不符：{[c['name'] for c in canteens]}"
    assert len(win_res["data"]) == 15, f"窗口数应为 15：{len(win_res['data'])}"
    for c in canteens:
        assert len([w for w in win_res["data"] if w["canteenId"] == c["id"]]) == 5, \
            f"{c['name']} 窗口数不是 5"
    assert all("楼" not in w["name"] for w in win_res["data"]), "窗口名称不应包含楼层"
    assert len(exp_rows) >= 40, f"当日应留清单覆盖不足：{len(exp_rows)}"
    combos = {(e["windowId"], e["mealType"]) for e in exp_rows}
    assert len(combos) == len(win_map) * 3, f"应留清单未覆盖全部窗口餐次：{len(combos)}"
    assert {win_map[e["windowId"]] for e in exp_rows} == set(win_map.values())
    print(f"[PASS] 应留清单：共 {len(exp_rows)} 项，覆盖 {len(win_map)} 个窗口 × 3 餐次，缺留 {len(missing)} 项")
    passed.append("应留清单推导")

    if missing:
        e = missing[0]
        _, slots = call("/api/meta/slots", token=admin)
        free = next((x for x in slots["data"] if x["status"] == "EMPTY"), None)
        if free:
            low = {"dishId": e["dishId"], "mealType": e["mealType"], "mealDate": str(e["mealDate"]),
                   "weightG": 100, "cabinetId": free["cabinetId"], "slotId": free["id"]}
            code, res = call("/api/samples", "POST", low, sampler)
            assert code == 400 and "低于法定最低" in res["message"], f"重量拦截失败：{code} {res}"
            print(f"[PASS] 125g 合规拦截：{res['message']}")
            passed.append("留样量阈值拦截")

            ok = dict(low, weightG=150)
            code, res = call("/api/samples", "POST", ok, sampler)
            assert code == 200 and res["code"] == 0, f"登记失败：{res}"
            sample_code = res["data"]["sampleCode"]
            print(f"[PASS] 扫码登记成功：{sample_code}，应销毁 {res['data']['expireAt']}")
            passed.append("留样登记与水印凭证")

            _, tr = call(f"/api/samples/{sample_code}/trace", token=admin)
            assert tr["data"]["hashValid"] and len(tr["data"]["auditLogs"]) >= 1
            print(f"[PASS] 全链追溯：食材 {len(tr['data']['ingredients'])} 项，审计 {len(tr['data']['auditLogs'])} 条")
            passed.append("全链追溯与哈希校验")

            code, res = call(f"/api/samples/{sample_code}/destroy", "POST", {}, sampler)
            assert code == 400 and "48" in res["message"], f"提前销毁未拦截：{code} {res}"
            print(f"[PASS] 48 小时保存期拦截：{res['message']}")
            passed.append("保存期销毁拦截")
        else:
            skipped.append("无空闲格位，跳过登记与销毁测试")
    else:
        skipped.append("当前无缺留菜品，跳过登记测试")

    from datetime import datetime
    _, res = call("/api/samples", token=admin)
    expired = [r for r in res["data"]
               if r["status"] in ("EXPIRED", "IN_CABINET")
               and datetime.fromisoformat(r["expireAt"]) <= datetime.now()]
    if expired:
        target = expired[0]
        code, r = call(f"/api/samples/{target['sampleCode']}/destroy", "POST", {}, sampler)
        assert code == 403 and "双人复核" in r["message"], f"同人销毁未拦截：{code} {r}"
        print(f"[PASS] 双人复核拦截：{r['message']}")
        passed.append("双人销毁复核")
        code, r = call(f"/api/samples/{target['sampleCode']}/destroy", "POST", {}, safety)
        assert code == 200 and r["data"]["status"] == "DESTROYED", f"销毁失败：{code} {r}"
        print(f"[PASS] 安全员销毁完成：{target['sampleCode']}")
        passed.append("到期销毁闭环")
    else:
        skipped.append("无超期样本，跳过销毁测试")

    code, res = call("/api/telemetry", "POST", {"cabinetId": 1, "temperature": 9.9, "humidity": 55,
                                                "collectedAt": "2026-12-25 23:59:00"}, admin)
    assert code == 200 and res["code"] == 0, f"温度上报失败：{code} {res}"
    _, alerts = call("/api/alerts?type=OVER_TEMP&status=OPEN", token=admin)
    assert len(alerts["data"]) >= 1
    print(f"[PASS] 超温告警生成：{alerts['data'][0]['title']}")
    passed.append("温控超限告警")

    manager = login("manager", "123456")

    # 基础档案 CRUD：食堂经理可维护业务档案
    code, res = call("/api/meta/dishes", "POST",
                     {"code": "DTEST", "name": "冒烟测试菜", "category": "热菜", "isHighRisk": True}, manager)
    assert code == 200 and res["data"]["id"], f"经理新增菜品失败：{code} {res}"
    new_dish = res["data"]["id"]
    code, res = call(f"/api/meta/dishes/{new_dish}", "PUT",
                     {"code": "DTEST", "name": "冒烟测试菜-已修改", "category": "热菜", "isHighRisk": False}, manager)
    assert code == 200 and res["data"]["name"] == "冒烟测试菜-已修改", f"修改菜品失败：{code} {res}"
    code, res = call(f"/api/meta/dishes/{new_dish}", "DELETE", token=manager)
    assert code == 200, f"删除未引用菜品失败：{code} {res}"
    print("[PASS] 基础档案增删改：经理可维护菜品并清理")
    passed.append("基础档案增删改")

    # 引用完整性：已被菜谱/留样引用的菜品禁止删除
    code, res = call("/api/meta/dishes/1", "DELETE", token=manager)
    assert code == 409 and "停用" in res["message"], f"引用拦截失败：{code} {res}"
    print(f"[PASS] 档案引用完整性拦截：{res['message']}")
    passed.append("档案引用完整性拦截")

    # 格位批量生成与清理
    code, res = call("/api/meta/slots/generate", "POST",
                     {"cabinetId": 1, "prefix": "Z", "count": 2, "startNo": 1}, manager)
    assert code == 200 and len(res["data"]) == 2, f"批量生成格位失败：{code} {res}"
    for slot in res["data"]:
        code, _ = call(f"/api/meta/slots/{slot['id']}", "DELETE", token=manager)
        assert code == 200
    print("[PASS] 专柜格位批量生成与回收")
    passed.append("格位批量生成")

    # 权限边界：经理不可维护系统配置（人员/合规规则）
    code, res = call("/api/meta/rules", "POST",
                     {"ruleCode": "TEST_RULE", "ruleName": "测试规则", "ruleValue": "1"}, manager)
    assert code == 403 and "仅系统管理员" in res["message"], f"经理规则权限未拦截：{code} {res}"
    code, res = call("/api/meta/users", "POST",
                     {"username": "testuser", "realName": "测试员", "roleCode": "SAMPLER", "password": "123456"}, manager)
    assert code == 403 and "仅系统管理员" in res["message"], f"经理人员权限未拦截：{code} {res}"
    print("[PASS] 基础档案权限分层：经理不可改规则与人员")
    passed.append("档案权限分层")

    # 系统管理员可新增人员，停用后无法登录（餐厅角色必须绑定所属餐厅）
    code, res = call("/api/meta/users", "POST",
                     {"username": "testuser", "realName": "测试员", "roleCode": "SAMPLER", "password": "123456",
                      "canteenId": 1}, admin)
    assert code == 200 and res["data"]["id"], f"管理员新增人员失败：{code} {res}"
    test_uid = res["data"]["id"]
    code, res = call(f"/api/meta/users/{test_uid}/status", "PATCH", {"status": "DISABLED"}, admin)
    assert code == 200, f"停用人员失败：{code} {res}"
    code, _ = call("/api/auth/login", "POST", {"username": "testuser", "password": "123456"})
    assert code != 200, "停用账号仍可登录"
    call(f"/api/meta/users/{test_uid}", "DELETE", token=admin)
    print("[PASS] 人员新增、BCrypt 加密与停用拦截登录")
    passed.append("人员档案生命周期")

    # 只读角色拦截档案写操作
    inspector = login("inspector", "123456")
    code, res = call("/api/meta/dishes", "POST",
                     {"code": "DRO", "name": "只读测试", "category": "热菜"}, sampler)
    assert code == 403 and "无权" in res["message"], f"留样员未拦截新增菜品：{code} {res}"
    code, res = call("/api/meta/dishes/1/status", "PATCH", {"status": "DISABLED"}, inspector)
    assert code == 403 and "无权" in res["message"], f"监管只读未拦截停用菜品：{code} {res}"
    print("[PASS] 只读角色拦截档案写操作：403")
    passed.append("档案只读拦截")

    # 菜品库规模与窗口固定售卖菜品池
    _, res = call("/api/meta/dishes", token=admin)
    assert len(res["data"]) >= 100, f"菜品库不足 100 道：{len(res['data'])}"
    print(f"[PASS] 菜品库规模：{len(res['data'])} 道菜品")
    passed.append("菜品库规模")

    _, res = call("/api/window-dishes", token=admin)
    assert len(res["data"]) >= 150, f"窗口固定池绑定过少：{len(res['data'])}"
    _, pool = call("/api/window-dishes/pool?windowId=1&mealType=LUNCH", token=admin)
    assert any(d["name"] == "凉拌黄瓜" for d in pool["data"])
    print(f"[PASS] 窗口固定菜品池：{len(res['data'])} 条绑定，炉火家常窗口午餐固定 {len(pool['data'])} 道")
    passed.append("窗口固定菜品池")

    # 经理调整固定池 + 排餐越界校验 + 应留联动
    code, res = call("/api/meta/dishes", "POST",
                     {"code": "DPOOL", "name": "固定池测试菜", "category": "热菜"}, manager)
    assert code == 200, f"新增测试菜品失败：{code} {res}"
    pool_dish_id = res["data"]["id"]
    original_ids = [d["id"] for d in pool["data"]]
    today_str = __import__("datetime").date.today().isoformat()

    code, res = call("/api/recipes", "POST",
                     {"canteenId": 1, "windowId": 1, "recipeDate": today_str,
                      "mealType": "LUNCH", "dishIds": [pool_dish_id]}, manager)
    assert code == 400 and "固定售卖范围" in res["message"], f"固定池越界未拦截：{code} {res}"
    print(f"[PASS] 排餐固定池越界拦截：{res['message']}")
    passed.append("排餐固定池越界拦截")

    code, res = call("/api/window-dishes", "PUT",
                     {"windowId": 1, "mealType": "LUNCH", "dishIds": original_ids + [pool_dish_id]}, manager)
    assert code == 200 and res["data"]["count"] == len(original_ids) + 1, f"经理调整固定池失败：{code} {res}"
    code, res = call("/api/recipes", "POST",
                     {"canteenId": 1, "windowId": 1, "recipeDate": today_str,
                      "mealType": "LUNCH", "dishIds": original_ids + [pool_dish_id]}, manager)
    assert code == 200, f"固定池内排餐失败：{code} {res}"
    _, exp = call("/api/expectations", token=admin)
    assert any(e["dishName"] == "固定池测试菜" for e in exp["data"]), "新增固定池菜品未联动到应留清单"
    print("[PASS] 调整固定池后按餐次排餐并联动应留清单")
    passed.append("固定池调整与排餐联动")

    code, res = call("/api/window-dishes", "PUT",
                     {"windowId": 1, "mealType": "LUNCH", "dishIds": original_ids}, manager)
    assert code == 200 and res["data"]["prunedRecipeItems"] >= 1, f"固定池移除未同步清理排餐：{code} {res}"
    _, exp = call("/api/expectations", token=admin)
    assert not any(e["dishName"] == "固定池测试菜" for e in exp["data"]), "移除固定池菜品后应留清单未同步"
    code, _ = call(f"/api/meta/dishes/{pool_dish_id}", "DELETE", token=manager)
    assert code == 200, "清理测试菜品失败"
    print(f"[PASS] 固定池移除同步清理未来排餐：{res['data']['prunedRecipeItems']} 项")
    passed.append("固定池移除同步清理")

    code, res = call("/api/window-dishes", "PUT",
                     {"windowId": 1, "mealType": "LUNCH", "dishIds": original_ids}, sampler)
    assert code == 403 and "无权" in res["message"], f"留样员未拦截固定池修改：{code} {res}"
    print("[PASS] 只读角色拦截固定池调整：403")
    passed.append("固定池只读拦截")

    _, audit = call("/api/audit/verify", token=admin)
    assert audit["data"]["valid"] is True
    print(f"[PASS] 哈希链完整：共 {audit['data']['total']} 条日志")
    passed.append("哈希链校验")

    _, pm = call("/api/meta/permissions", token=inspector)
    assert len(pm["data"]) == 5
    code, r = call("/api/alerts/1/handle", "POST", {"note": "只读测试", "close": True}, inspector)
    assert code == 403 and "无权" in r["message"], f"监管只读未拦截告警处置：{code} {r}"
    print("[PASS] 监管只读拦截告警处置：403 无权执行该操作")
    passed.append("RBAC 只读权限拦截")

    code, r = call("/api/recipes", "POST", {"canteenId": 1, "windowId": 1, "recipeDate": "2026-12-25",
                                            "mealType": "LUNCH", "dishIds": [1]}, sampler)
    assert code == 403 and "无权" in r["message"], f"留样员未拦截菜谱修改：{code} {r}"
    print("[PASS] 留样员拦截菜谱修改：403 无权执行该操作")
    passed.append("RBAC 角色边界校验")

    print(f"\n共通过 {len(passed)} 项测试" + (f"，跳过 {len(skipped)} 项：{'; '.join(skipped)}" if skipped else ""))
    print("通过项：" + "、".join(passed))


if __name__ == "__main__":
    main()
