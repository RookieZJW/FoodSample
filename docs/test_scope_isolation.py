"""餐厅数据范围隔离回归测试。

验证「一个餐厅一套人马」的数据隔离口径：
- 每个餐厅 1 名餐厅经理（MANAGER）、1 名食品安全员（SAFETY）、不少于 2 名留样员（SAMPLER）；
- 餐厅角色只能看到、只能操作本餐厅的业务数据；跨餐厅读取/写入统一 403「无权访问其他餐厅的业务数据」；
- 管理员（ADMIN）与监管只读（INSPECTOR）为全局范围，可看全部餐厅，但监管只读不可写。

运行：python docs/test_scope_isolation.py（需后端刚启动的干净演示库，127.0.0.1:8080）
说明：脚本以「不依赖具体种子数据量」的方式编写，可在任意干净库上重复执行。
"""
import json
import urllib.request
import urllib.error
from collections import Counter

BASE = "http://127.0.0.1:8080"
ADMIN_PWD = "admin123"
PWD = "123456"  # 其余演示账号统一密码

passed = []
SCOPE_MSG = "无权访问其他餐厅的业务数据"


def call(path, method="GET", body=None, token=None, raw=False):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    if data is not None:
        req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            payload = resp.read()
            if raw:
                return resp.status, payload, dict(resp.headers)
            return resp.status, json.loads(payload.decode())
    except urllib.error.HTTPError as e:
        payload = e.read()
        try:
            return e.code, json.loads(payload.decode())
        except Exception:
            return e.code, {"raw": payload.decode(errors="replace")}


def login(user, pwd=PWD):
    code, res = call("/api/auth/login", "POST", {"username": user, "password": pwd})
    assert code == 200 and res["code"] == 0, f"登录失败：{user} {res}"
    return res["data"]["token"], res["data"]["user"]


def ok(code, res, what=""):
    assert code == 200 and res.get("code") == 0, f"{what} 失败：{code} {res}"


def deny(code, res, msg_part=SCOPE_MSG, what=""):
    assert code == 403, f"{what} 应返回 403，实际 {code} {res}"
    assert msg_part in (res.get("message") or ""), f"{what} 提示不符：{res.get('message')}"


def main():
    # ------------------------------------------------------------------ 0. 账号与人员配比
    admin, _ = login("admin", ADMIN_PWD)
    inspector, _ = login("inspector")
    mgr = {c: login(f"manager{c if c > 1 else ''}")[0] for c in (1, 2, 3)}
    safe = {c: login(f"safety{c if c > 1 else ''}")[0] for c in (1, 2, 3)}
    samp = {c: login(f"sampler{c + (c - 1) if c > 1 else ''}")[0] for c in (1, 2, 3)}
    sampler, _ = login("sampler")

    code, res = call("/api/meta/users", token=admin)
    ok(code, res, "管理员查人员")
    users = res["data"]
    for c in (1, 2, 3):
        active = [u for u in users if u["canteenId"] == c and u["status"] == "ACTIVE"]
        roles = Counter(u["roleCode"] for u in active)
        assert roles["MANAGER"] == 1, f"餐厅 {c} 经理数应为 1：{roles}"
        assert roles["SAFETY"] == 1, f"餐厅 {c} 安全员数应为 1：{roles}"
        assert roles["SAMPLER"] >= 2, f"餐厅 {c} 留样员应至少 2 名：{roles}"
    assert all(u["canteenId"] is None for u in users if u["roleCode"] in ("ADMIN", "INSPECTOR")), \
        "全局角色不应绑定餐厅"
    assert all(u["canteenId"] in (1, 2, 3) for u in users if u["roleCode"] in ("MANAGER", "SAFETY", "SAMPLER")), \
        "餐厅角色必须绑定所属餐厅"
    print(f"[PASS] 人员配比：3 个餐厅各 1 名经理、1 名安全员、≥2 名留样员（共 {len(users)} 个账号）")
    passed.append("人员配比")

    # ------------------------------------------------------------------ 1. 菜单/菜单级数据范围
    # 餐厅角色看到的餐厅/窗口/专柜/格位/人员全部落在本餐厅
    full = {"canteens": call("/api/meta/canteens", token=admin)[1]["data"],
            "windows": call("/api/meta/windows", token=admin)[1]["data"],
            "cabinets": call("/api/meta/cabinets", token=admin)[1]["data"],
            "slots": call("/api/meta/slots", token=admin)[1]["data"]}
    assert len(full["canteens"]) == 3 and len(full["windows"]) == 15, "演示库基础档案不完整"
    for c in (1, 2, 3):
        token = mgr[c]
        _, r = call("/api/meta/canteens", token=token)
        assert [x["id"] for x in r["data"]] == [c], f"经理{c} 看到了其他餐厅：{r['data']}"
        _, r = call("/api/meta/windows", token=token)
        assert r["data"] and all(x["canteenId"] == c for x in r["data"]), f"经理{c} 窗口越界"
        assert len(r["data"]) == 5
        _, r = call("/api/meta/cabinets", token=token)
        assert len(r["data"]) == 1 and r["data"][0]["canteenId"] == c
        cab_id = r["data"][0]["id"]
        _, r = call("/api/meta/slots", token=token)
        expect_slots = len([s for s in full["slots"] if s["cabinetId"] == cab_id])
        assert expect_slots >= 4 and len(r["data"]) == expect_slots \
            and all(x["cabinetId"] == cab_id for x in r["data"]), f"经理{c} 格位范围不符"
        _, r = call("/api/meta/users", token=token)
        assert all(u["canteenId"] == c for u in r["data"]) and len(r["data"]) >= 4
        _, r = call("/api/dashboard/summary", token=token)
        assert [t["cabinetId"] for t in r["data"]["cabinetTemps"]] == [cab_id]
    print("[PASS] 档案按餐厅收敛：经理仅见本餐厅 1 餐厅 / 5 窗口 / 1 专柜 / 4 格位 / 本店人员 / 本店柜温")
    passed.append("档案范围收敛")

    # 三种餐厅角色在 /api/samples、/api/expectations、/api/alerts、/api/recipes 全部只出现本餐厅
    for c in (1, 2, 3):
        for token in (mgr[c], safe[c], samp[c]):
            _, r = call("/api/samples", token=token)
            assert all(x["canteenId"] == c for x in r["data"]), f"餐厅 {c} 留样列表越界"
            _, r = call("/api/expectations", token=token)
            assert all(x["canteenId"] == c for x in r["data"]), f"餐厅 {c} 应留清单越界"
            _, r = call("/api/alerts", token=token)
            assert all(x["canteenId"] == c for x in r["data"]), f"餐厅 {c} 告警越界"
            _, r = call("/api/recipes", token=token)
            assert all(x["canteenId"] == c for x in r["data"]), f"餐厅 {c} 菜谱越界"
    # 显式查询其他餐厅的应留清单 -> 403
    deny(*call("/api/expectations?canteenId=2", token=mgr[1]), what="经理1 查餐厅2应留")
    deny(*call("/api/expectations?canteenId=3", token=safe[1]), what="安全员1 查餐厅3应留")
    deny(*call("/api/recipes?canteenId=2", token=mgr[1]), what="经理1 查餐厅2菜谱")
    _, r = call("/api/expectations?canteenId=2", token=admin)
    assert r["data"] and all(x["canteenId"] == 2 for x in r["data"])
    print("[PASS] 业务列表隔离：留样/应留/告警/菜谱仅本餐厅，显式越界 canteenId 参数返回 403")
    passed.append("业务列表隔离")

    # ------------------------------------------------------------------ 2. 跨餐厅详情与写操作全部 403
    _, all_samples = call("/api/samples", token=admin)
    rec = next(x for x in all_samples["data"] if x["canteenId"] == 1)
    sc = rec["sampleCode"]

    deny(*call(f"/api/samples/{sc}", token=mgr[2]), what="经理2 查餐厅1留样详情")
    deny(*call(f"/api/samples/{sc}", token=safe[3]), what="安全员3 查餐厅1留样详情")
    deny(*call(f"/api/samples/{sc}/trace", token=samp[2]), what="留样员2 查餐厅1追溯")
    deny(*call(f"/api/samples/{sc}/trace", token=mgr[3]), what="经理3 查餐厅1追溯")
    deny(*call(f"/api/samples/{sc}/approve", "POST", {"approved": True, "note": "越权"}, mgr[2]), what="经理2 审批餐厅1留样")
    deny(*call(f"/api/samples/{sc}/destroy", "POST", {}, safe[2]), what="安全员2 销毁餐厅1留样")
    pending = next((x for x in all_samples["data"] if x["status"] == "PENDING_SUPPLEMENT"), None)
    if pending:
        deny(*call(f"/api/samples/{pending['sampleCode']}/approve", "POST", {"approved": True, "note": "越权"},
                   safe[2]), what="安全员2 审批餐厅1待审留样")

    # 本餐厅角色读自己的留样：200，且追溯页不暴露全链审计
    code, r = call(f"/api/samples/{sc}", token=samp[1])
    ok(code, r, "留样员1 查本店留样")
    assert r["data"]["sampleCode"] == sc
    code, r = call(f"/api/samples/{sc}/trace", token=samp[1])
    ok(code, r, "留样员1 追溯本店留样")
    assert r["data"]["auditVisible"] is False and r["data"]["auditLogs"] == [], "餐厅角色不应看到全链存证审计"
    code, r = call(f"/api/samples/{sc}/trace", token=inspector)
    ok(code, r, "监管追溯")
    assert r["data"]["auditVisible"] is True, "全局角色应可见存证审计入口"
    assert r["data"]["hashValid"] is True and r["data"]["auditTotal"] >= 0
    # 演示库直接灌入的历史留样可能没有单独的审计日志，只有经接口登记/审批/销毁的留样才有哈希链记录
    if r["data"]["auditLogs"]:
        assert all(x.get("entityCode") == sc or x.get("sampleCode") == sc for x in r["data"]["auditLogs"]), \
            "追溯审计日志必须只属于该留样"
    print(f"[PASS] 跨餐厅留样访问全部 403（详情/追溯/审批/销毁）；本店追溯 auditVisible=false，全局=true"
          f"（该留样审计 {len(r['data']['auditLogs'])} 条）")
    passed.append("跨餐厅留样访问拦截")

    # 跨餐厅写档案：窗口/专柜/格位/菜谱/固定池
    w2 = next(w for w in full["windows"] if w["canteenId"] == 2)
    cab1 = next(x for x in full["cabinets"] if x["canteenId"] == 1)
    cab2 = next(x for x in full["cabinets"] if x["canteenId"] == 2)
    slot2 = next(s for s in full["slots"] if s["cabinetId"] == cab2["id"])
    deny(*call("/api/meta/windows", "POST", {"canteenId": 2, "code": "WX01", "name": "越权窗口"}, mgr[1]),
         what="经理1 在餐厅2建窗口")
    deny(*call(f"/api/meta/windows/{w2['id']}", "PUT", {"canteenId": 2, "code": w2["code"], "name": "越权改名"}, mgr[1]),
         what="经理1 改餐厅2窗口")
    deny(*call(f"/api/meta/windows/{w2['id']}/status", "PATCH", {"status": "DISABLED"}, mgr[1]),
         what="经理1 停用餐厅2窗口")
    deny(*call(f"/api/meta/windows/{w2['id']}", "DELETE", token=mgr[1]), what="经理1 删餐厅2窗口")
    deny(*call("/api/meta/cabinets", "POST", {"canteenId": 2, "code": "CABX", "name": "越权专柜"}, mgr[1]),
         what="经理1 在餐厅2建专柜")
    deny(*call(f"/api/meta/cabinets/{cab2['id']}", "PUT",
               {"canteenId": 2, "code": cab2["code"], "name": "越权"}, mgr[1]), what="经理1 改餐厅2专柜")
    deny(*call(f"/api/meta/cabinets/{cab2['id']}/status", "PATCH", {"status": "DISABLED"}, mgr[1]),
         what="经理1 停用餐厅2专柜")
    deny(*call(f"/api/meta/cabinets/{cab2['id']}", "DELETE", token=mgr[1]), what="经理1 删餐厅2专柜")
    deny(*call("/api/meta/slots", "POST", {"cabinetId": cab2["id"], "code": "ZX01"}, mgr[1]),
         what="经理1 在餐厅2建格位")
    deny(*call(f"/api/meta/slots/{slot2['id']}", "PUT", {"cabinetId": cab2["id"], "code": "ZX02"}, mgr[1]),
         what="经理1 改餐厅2格位")
    deny(*call(f"/api/meta/slots/{slot2['id']}/status", "PATCH", {"status": "DISABLED"}, mgr[1]),
         what="经理1 停用餐厅2格位")
    deny(*call(f"/api/meta/slots/{slot2['id']}", "DELETE", token=mgr[1]), what="经理1 删餐厅2格位")
    deny(*call("/api/meta/slots/generate", "POST", {"cabinetId": cab2["id"], "prefix": "X", "count": 1, "startNo": 1}, mgr[1]),
         what="经理1 批量生成餐厅2格位")
    deny(*call("/api/recipes", "POST", {"canteenId": 2, "windowId": w2["id"], "recipeDate": "2099-01-01",
                                        "mealType": "LUNCH", "dishIds": [1]}, mgr[1]),
         what="经理1 给餐厅2排餐")
    code, r = call("/api/recipes", "POST", {"canteenId": 1, "windowId": w2["id"], "recipeDate": "2099-01-01",
                                            "mealType": "LUNCH", "dishIds": [1]}, mgr[1])
    assert code == 400 and "窗口与所属餐厅不匹配" in r["message"], \
        f"用他家窗口给本店排餐应被拦截（窗口-餐厅不匹配）：{code} {r}"
    r1 = next(x for x in call("/api/recipes", token=admin)[1]["data"] if x["canteenId"] == 2)
    deny(*call(f"/api/recipes/{r1['id']}/items", token=mgr[1]), what="经理1 看餐厅2菜谱明细")
    deny(*call("/api/window-dishes", "PUT", {"windowId": w2["id"], "mealType": "LUNCH", "dishIds": [1]}, mgr[1]),
         what="经理1 改餐厅2固定池")
    deny(*call(f"/api/window-dishes/pool?windowId={w2['id']}&mealType=LUNCH", token=mgr[1]),
         what="经理1 读餐厅2固定池")
    deny(*call(f"/api/window-dishes?windowId={w2['id']}", token=safe[1]), what="安全员1 显式查餐厅2固定池")
    _, r = call("/api/window-dishes", token=mgr[1])
    mine_win_ids = {w["id"] for w in full["windows"] if w["canteenId"] == 1}
    assert r["data"] and all(x["windowId"] in mine_win_ids for x in r["data"]), "固定池列表越界"
    w1 = next(w for w in full["windows"] if w["canteenId"] == 1)
    deny(*call(f"/api/window-dishes?windowId={w2['id']}", token=mgr[1]), what="经理1 显式查餐厅2窗口固定池")
    deny(*call(f"/api/window-dishes?windowId={w2['id']}", token=samp[1]), what="留样员1 显式查餐厅2窗口固定池")
    _, r = call(f"/api/window-dishes?windowId={w1['id']}", token=mgr[1])
    assert r["data"], "经理1 应能查本餐厅窗口固定池"
    print("[PASS] 跨餐厅档案写操作全部 403：窗口/专柜/格位/批量生成/菜谱/固定池")
    passed.append("跨餐厅档案写入拦截")

    # 跨餐厅告警处置
    _, alerts = call("/api/alerts", token=admin)
    foreign = next((a for a in alerts["data"] if a["canteenId"] == 1), None)
    if foreign:
        deny(*call(f"/api/alerts/{foreign['id']}/handle", "POST", {"note": "越权", "close": True}, mgr[2]),
             what="经理2 处置餐厅1告警")
        deny(*call(f"/api/alerts/{foreign['id']}/handle", "POST", {"note": "越权", "close": True}, safe[3]),
             what="安全员3 处置餐厅1告警")
    print("[PASS] 跨餐厅告警处置返回 403")
    passed.append("跨餐厅告警处置拦截")

    # 跨餐厅留样登记：用餐厅2 的柜/格登记
    _, exp1 = call("/api/expectations/missing", token=admin)
    miss2 = next((e for e in exp1["data"] if e["canteenId"] == 2), None)
    if miss2:
        deny(*call("/api/samples", "POST", {"dishId": miss2["dishId"], "mealType": miss2["mealType"],
                                            "mealDate": str(miss2["mealDate"]), "weightG": 150,
                                            "cabinetId": cab2["id"], "slotId": slot2["id"]}, samp[1]),
             what="留样员1 在餐厅2留样柜登记")
    print("[PASS] 跨餐厅留样登记返回 403")
    passed.append("跨餐厅留样登记拦截")

    # ------------------------------------------------------------------ 3. 全局共享档案与全局审计仅全局角色可见
    for token, who in ((mgr[1], "经理1"), (safe[1], "安全员1"), (samp[1], "留样员1")):
        code, r = call("/api/meta/suppliers", token=token)
        deny(code, r, "无权查看供应商与食材档案", f"{who} 查供应商")
        code, r = call("/api/meta/ingredients", token=token)
        deny(code, r, "无权查看供应商与食材档案", f"{who} 查食材")
        deny(*call("/api/audit/logs", token=token), "无权执行该操作", f"{who} 查存证日志")
        deny(*call("/api/audit/verify", token=token), "无权执行该操作", f"{who} 校验哈希链")
        code, r = call("/api/samples/reports/export", token=token)
        assert code == 403, f"{who} 导出应 403：{code}"
    for token, who in ((admin, "管理员"), (inspector, "监管")):
        code, r = call("/api/meta/suppliers", token=token)
        ok(code, r, f"{who} 查供应商")
        code, r = call("/api/meta/ingredients", token=token)
        ok(code, r, f"{who} 查食材")
        code, r = call("/api/audit/verify", token=token)
        ok(code, r, f"{who} 校验哈希链")
        code, payload, _ = call("/api/samples/reports/export", token=token, raw=True)
        assert code == 200 and payload[:2] == b"PK", f"{who} 导出台账失败：{code}"
    print("[PASS] 全局档案/存证审计/台账导出：餐厅角色 401→403 拦截，管理员与监管放行")
    passed.append("全局能力边界")

    # ------------------------------------------------------------------ 4. 角色能力：留样员不可审批/处置告警，安全员与经理可
    for token, who in ((samp[1], "留样员1"),):
        deny(*call(f"/api/samples/{sc}/approve", "POST", {"approved": True, "note": "x"}, token),
             "无权执行该操作", f"{who} 审批")
        if foreign:
            deny(*call(f"/api/alerts/{foreign['id']}/handle", "POST", {"note": "x", "close": True}, token),
                 "无权执行该操作", f"{who} 处置告警")
        deny(*call("/api/recipes", "POST", {"canteenId": 1, "windowId": 1, "recipeDate": "2099-01-01",
                                            "mealType": "LUNCH", "dishIds": [1]}, token),
             "无权执行该操作", f"{who} 排餐")
    for token, who in ((safe[1], "安全员1"),):
        deny(*call("/api/recipes", "POST", {"canteenId": 1, "windowId": 1, "recipeDate": "2099-01-01",
                                            "mealType": "LUNCH", "dishIds": [1]}, token),
             "无权执行该操作", f"{who} 排餐")
        deny(*call("/api/meta/windows", "POST", {"canteenId": 1, "code": "WX02", "name": "越权"}, token),
             "仅系统管理员或餐厅经理", f"{who} 建窗口")
    for token, who in ((safe[2], "安全员2"), (mgr[2], "经理2")):
        deny(*call("/api/meta/rules", "POST", {"ruleCode": "X", "ruleName": "x", "ruleValue": "1"}, token),
             "仅系统管理员", f"{who} 改合规规则")
        deny(*call("/api/meta/users", "POST", {"username": "x", "realName": "x", "roleCode": "SAMPLER",
                                               "password": "123456", "canteenId": 2}, token),
             "仅系统管理员", f"{who} 管人员")
    code, r = call("/api/meta/canteens", token=mgr[1])
    ok(code, r, "经理读餐厅")
    deny(*call("/api/meta/canteens", "POST", {"code": "C99", "name": "越权餐厅"}, mgr[1]),
         "当前角色无权执行该操作", "经理新建餐厅")
    code, r = call("/api/meta/rules", token=mgr[1])
    ok(code, r, "经理读规则")
    print("[PASS] 角色能力边界：留样员不可审批/处置/排餐；安全员档案只读；经理不含人员与规则；监管只读")
    passed.append("角色能力边界")

    # ------------------------------------------------------------------ 5. 人员配比约束（每餐厅 1 经理 1 安全员，≥2 留样员）
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_mgr", "realName": "二经理", "roleCode": "MANAGER", "password": PWD, "canteenId": 1}, admin)
    assert code == 409 and "仅允许 1 名" in r["message"], f"第二经理未拦截：{code} {r}"
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_safe", "realName": "二安全员", "roleCode": "SAFETY", "password": PWD, "canteenId": 2}, admin)
    assert code == 409 and "仅允许 1 名" in r["message"], f"第二安全员未拦截：{code} {r}"
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_samp", "realName": "三留样员", "roleCode": "SAMPLER", "password": PWD, "canteenId": 3}, admin)
    ok(code, r, "第三留样员应允许")
    new_uid = r["data"]["id"]
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_noc", "realName": "无店", "roleCode": "SAMPLER", "password": PWD}, admin)
    assert code == 400 and "必须绑定所属餐厅" in r["message"], f"餐厅角色未绑定未拦截：{code} {r}"
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_g", "realName": "全局", "roleCode": "INSPECTOR", "password": PWD, "canteenId": 1}, admin)
    assert code == 400 and "无需绑定餐厅" in r["message"], f"全局角色绑定餐厅未拦截：{code} {r}"
    # 停用留样员：逐个停用，当剩余启用留样员不足 2 名时必须被 409 拦截
    code, r = call(f"/api/meta/users/{new_uid}/status", "PATCH", {"status": "DISABLED"}, admin)
    ok(code, r, "新增留样员可停用（保留原 2 名）")
    call(f"/api/meta/users/{new_uid}", "DELETE", token=admin)
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_samp2", "realName": "三留样员", "roleCode": "SAMPLER", "password": PWD, "canteenId": 1}, admin)
    ok(code, r, "餐厅1可新增第 3 名留样员")
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_samp3", "realName": "四留样员", "roleCode": "SAMPLER", "password": PWD, "canteenId": 1}, admin)
    ok(code, r, "餐厅1可新增第 4 名留样员")
    _, r = call("/api/meta/users", token=admin)
    c1_samplers = [u for u in r["data"] if u["canteenId"] == 1 and u["roleCode"] == "SAMPLER"]
    assert len(c1_samplers) >= 4
    extra = [u for u in c1_samplers if u["username"].startswith("t_samp")]
    assert len(extra) == 2
    # 第 3 名（新增 t_samp2）停用后剩 3 名启用 → 允许；第 4 名停用后剩 2 名启用 → 仍允许
    code, r = call(f"/api/meta/users/{extra[0]['id']}/status", "PATCH", {"status": "DISABLED"}, admin)
    assert code == 200, f"停用到剩 3 名应允许：{code} {r}"
    code, r = call(f"/api/meta/users/{extra[1]['id']}/status", "PATCH", {"status": "DISABLED"}, admin)
    assert code == 200, f"停用到剩 2 名应允许：{code} {r}"
    # 此时该餐厅仅剩 2 名启用留样员，再停用其中任一名 → 409
    _, r = call("/api/meta/users", token=admin)
    remaining = [u for u in r["data"] if u["canteenId"] == 1 and u["roleCode"] == "SAMPLER" and u["status"] == "ACTIVE"]
    assert len(remaining) == 2
    code, r = call(f"/api/meta/users/{remaining[0]['id']}/status", "PATCH", {"status": "DISABLED"}, admin)
    assert code == 409 and "至少需保留 2 名" in r["message"], f"剩 2 名时未拦截停用：{code} {r}"
    # 把其中一名调去别的餐厅（餐厅 2 已有 2 名留样员，调过去不影响其下限）→ 原餐厅剩 1 名，必须拦截
    code, r = call(f"/api/meta/users/{remaining[0]['id']}", "PUT",
                   {"username": remaining[0]["username"], "realName": remaining[0]["realName"],
                    "roleCode": "SAMPLER", "canteenId": 2}, admin)
    assert code == 409 and "至少需保留 2 名" in r["message"], f"调离跌破下限未拦截：{code} {r}"
    # 清理临时账号
    for u in extra:
        call(f"/api/meta/users/{u['id']}", "DELETE", token=admin)
    # 经理/安全员：停用后可再补 1 名（停用状态不占名额，启用状态才占）
    _, r = call("/api/meta/users", token=admin)
    m1 = next(u for u in r["data"] if u["canteenId"] == 1 and u["roleCode"] == "MANAGER" and u["status"] == "ACTIVE")
    code, r = call(f"/api/meta/users/{m1['id']}/status", "PATCH", {"status": "DISABLED"}, admin)
    assert code == 200, f"停用经理失败：{code} {r}"
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_mgr2", "realName": "继任经理", "roleCode": "MANAGER", "password": PWD, "canteenId": 1}, admin)
    ok(code, r, "停用原经理后应可新增继任经理")
    new_mgr = r["data"]["id"]
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_mgr3", "realName": "第三经理", "roleCode": "MANAGER", "password": PWD, "canteenId": 1}, admin)
    assert code == 409 and "仅允许 1 名" in r["message"], f"启用经理占名额时仍应拦截第二经理：{code} {r}"
    code, r = call(f"/api/meta/users/{new_mgr}", "DELETE", token=admin)
    ok(code, r, "清理继任经理")
    code, r = call(f"/api/meta/users/{m1['id']}/status", "PATCH", {"status": "ACTIVE"}, admin)
    assert code == 200, f"恢复原经理失败：{code} {r}"
    # 停用状态的第二经理可以被创建（不占名额），但启用态第二经理会被拒
    code, r = call("/api/meta/users", "POST",
                   {"username": "t_mgr4", "realName": "停用态经理", "roleCode": "MANAGER", "password": PWD,
                    "canteenId": 2, "status": "DISABLED"}, admin)
    ok(code, r, "停用态第二经理不占名额（允许创建但不可启用）")
    t_mgr4 = r["data"]["id"]
    code, r = call(f"/api/meta/users/{t_mgr4}/status", "PATCH", {"status": "ACTIVE"}, admin)
    assert code == 409 and "仅允许 1 名" in r["message"], f"停用态经理启用时应拦截：{code} {r}"
    code, r = call(f"/api/meta/users/{t_mgr4}", "DELETE", token=admin)
    ok(code, r, "清理停用态经理")
    _, r = call("/api/meta/users", token=admin)
    for c in (1, 2, 3):
        active = [u for u in r["data"] if u["canteenId"] == c and u["status"] == "ACTIVE"]
        roles = Counter(u["roleCode"] for u in active)
        assert roles["MANAGER"] == 1 and roles["SAFETY"] == 1 and roles["SAMPLER"] >= 2
    print("[PASS] 人员配比约束：每店仅 1 名启用经理/安全员（停用不占名额），留样员可多但启用不得少于 2 名")
    passed.append("人员配比约束")

    # ------------------------------------------------------------------ 6. 管理员全局视角：能看到 3 个餐厅的全部数据
    _, r = call("/api/samples", token=admin)
    canteens_seen = {x["canteenId"] for x in r["data"]}
    assert canteens_seen <= {1, 2, 3}
    _, r = call("/api/meta/users", token=admin)
    assert {u["canteenId"] for u in r["data"] if u["canteenId"]} == {1, 2, 3}
    _, r = call("/api/dashboard/summary", token=admin)
    assert len(r["data"]["cabinetTemps"]) == 3, "管理员看板应包含 3 个餐厅的柜温"
    _, r = call("/api/meta/slots", token=admin)
    assert len(r["data"]) == 16, f"管理员应看到全部 16 个格位：{len(r['data'])}"
    print("[PASS] 管理员全局视角：3 餐厅柜温、16 格位、3 店人员与留样均可管理")
    passed.append("管理员全局视角")

    print(f"\n共通过 {len(passed)} 项测试：" + "、".join(passed))


if __name__ == "__main__":
    main()
