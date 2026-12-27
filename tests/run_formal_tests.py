#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Formal API tests for lab-booking. Writes results under tests/. Never logs DB passwords."""
from __future__ import annotations

import json
import os
import threading
import time
import traceback
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple
from urllib import error, request

BASE = os.environ.get("LAB_API_BASE", "http://127.0.0.1:8080/api")
PASSWORD = "Lab@2026"
MARK = "[TC-TEST]"
PROTECTED_NO = "R202612271330000527"
OUT_DIR = Path("/workspace/lab-booking/tests")
FRONTEND_MENUS = Path("/workspace/lab-booking/frontend/src/router/menus.js")
FRONTEND_ROUTER = Path("/workspace/lab-booking/frontend/src/router/index.js")

results: List[Dict[str, Any]] = []
created_reservations: List[Dict[str, Any]] = []  # {id, no, by, status_hint}
created_equipment_ids: List[int] = []
stock_txn_ids_to_reverse: List[int] = []
completed_leftovers: List[str] = []
cleanup_notes: List[str] = []
baseline_stocks: Dict[int, float] = {}


def now_local() -> datetime:
    return datetime.now().astimezone()


def fmt(dt: datetime) -> str:
    return dt.strftime("%Y-%m-%d %H:%M:%S")


def round_half_up(dt: datetime) -> datetime:
    dt = dt.replace(second=0, microsecond=0)
    if dt.minute in (0, 30):
        return dt
    if dt.minute < 30:
        return dt.replace(minute=30)
    return (dt + timedelta(hours=1)).replace(minute=0)


def http(method: str, path: str, token: Optional[str] = None, body: Any = None, timeout: float = 30.0) -> Dict[str, Any]:
    url = path if path.startswith("http") else f"{BASE}{path}"
    data = None
    headers = {"Accept": "application/json"}
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = request.Request(url, data=data, headers=headers, method=method)
    try:
        with request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            try:
                payload = json.loads(raw) if raw else None
            except json.JSONDecodeError:
                payload = {"_raw": raw}
            return {"ok": True, "status": resp.status, "body": payload, "error": None}
    except error.HTTPError as e:
        raw = e.read().decode("utf-8", errors="replace")
        try:
            payload = json.loads(raw) if raw else None
        except json.JSONDecodeError:
            payload = {"_raw": raw}
        return {"ok": False, "status": e.code, "body": payload, "error": str(e)}
    except Exception as e:
        return {"ok": False, "status": 0, "body": None, "error": f"{type(e).__name__}: {e}"}


def code_of(resp: Dict[str, Any]) -> Optional[int]:
    b = resp.get("body") or {}
    if isinstance(b, dict):
        return b.get("code")
    return None


def data_of(resp: Dict[str, Any]) -> Any:
    b = resp.get("body") or {}
    if isinstance(b, dict):
        return b.get("data")
    return None


def msg_of(resp: Dict[str, Any]) -> str:
    b = resp.get("body") or {}
    if isinstance(b, dict):
        return str(b.get("message") or "")
    return ""


def record(case_id: str, title: str, expected: str, passed: bool, actual: str, evidence: str = ""):
    results.append({
        "id": case_id,
        "title": title,
        "expected": expected,
        "passed": passed,
        "actual": actual,
        "evidence": evidence,
        "at": fmt(now_local()),
    })
    flag = "PASS" if passed else "FAIL"
    print(f"[{flag}] {case_id} {title} :: {actual[:180]}")


def login(username: str, password: str = PASSWORD) -> Dict[str, Any]:
    return http("POST", "/auth/login", body={"username": username, "password": password})


def token_of(resp: Dict[str, Any]) -> Optional[str]:
    d = data_of(resp) or {}
    if isinstance(d, dict):
        return d.get("token")
    return None


def user_of(resp: Dict[str, Any]) -> Dict[str, Any]:
    d = data_of(resp) or {}
    if isinstance(d, dict):
        return d.get("user") or {}
    return {}


def track_res(resp: Dict[str, Any], by: str):
    d = data_of(resp)
    if isinstance(d, dict) and d.get("id"):
        created_reservations.append({
            "id": d["id"],
            "no": d.get("reservationNo"),
            "by": by,
            "status": d.get("status"),
        })


def cancel_res(admin_token: str, owner_token: Optional[str], rid: int, as_admin: bool = True) -> Dict[str, Any]:
    if as_admin:
        return http("POST", f"/reservations/{rid}/cancel", token=admin_token, body={"reason": f"{MARK} cleanup cancel"})
    assert owner_token
    return http("POST", f"/reservations/{rid}/cancel", token=owner_token, body={"reason": f"{MARK} cleanup"})


def reject_res(admin_token: str, rid: int) -> Dict[str, Any]:
    return http("POST", f"/reservations/{rid}/audit", token=admin_token, body={"action": "REJECT", "comment": f"{MARK} cleanup reject"})


def get_consumable(admin_token: str, cid: int) -> Dict[str, Any]:
    r = http("GET", f"/consumables/{cid}", token=admin_token)
    return data_of(r) or {}


def warnings_ids(admin_token: str) -> List[int]:
    r = http("GET", "/stock/warnings?page=1&size=100", token=admin_token)
    d = data_of(r) or {}
    return [x["consumableId"] for x in (d.get("list") or [])]


def next_free_slot(equipment_id: int, token: str, start_from: datetime, duration_min: int = 30, search_days: int = 10) -> Optional[Tuple[datetime, datetime]]:
    """Find a free [start,end) slot on equipment within open hours."""
    cur = round_half_up(start_from + timedelta(minutes=1))
    end_limit = now_local() + timedelta(days=search_days)
    while cur < end_limit:
        if cur.hour < 8:
            cur = cur.replace(hour=8, minute=0)
        end = cur + timedelta(minutes=duration_min)
        if end.hour > 22 or (end.hour == 22 and end.minute > 0) or end.day != cur.day:
            cur = (cur + timedelta(days=1)).replace(hour=8, minute=0)
            continue
        if cur <= now_local():
            cur += timedelta(minutes=30)
            continue
        # conflict check via API if student/teacher token; else occupancy
        chk = http("POST", "/reservations/conflict-check", token=token, body={
            "equipmentId": equipment_id,
            "startTime": fmt(cur),
            "endTime": fmt(end),
        })
        d = data_of(chk) or {}
        if chk.get("status") == 200 and d.get("available") is True:
            return cur, end
        # if admin token cannot conflict-check, use occupancy
        if chk.get("status") == 403:
            date_s = cur.strftime("%Y-%m-%d")
            occ = http("GET", f"/equipment/{equipment_id}/occupancy?date={date_s}", token=token)
            od = data_of(occ) or {}
            occupied = od.get("occupied") or []
            conflict = False
            for o in occupied:
                os_ = datetime.strptime(o["startTime"], "%Y-%m-%d %H:%M:%S").replace(tzinfo=cur.tzinfo)
                oe = datetime.strptime(o["endTime"], "%Y-%m-%d %H:%M:%S").replace(tzinfo=cur.tzinfo)
                if os_ < end and cur < oe:
                    conflict = True
                    break
            if not conflict and cur > now_local():
                return cur, end
        cur += timedelta(minutes=30)
    return None


def run():
    global baseline_stocks
    t0 = now_local()
    print("=== Formal tests start", fmt(t0), "BASE=", BASE)

    # ---------- AUTH-01 ----------
    r_admin = login("admin01")
    r_teacher = login("T2026001")
    r_s1 = login("S2026001")
    r_s2 = login("S2026002")
    r_admin2 = login("admin02")
    admin = token_of(r_admin)
    teacher = token_of(r_teacher)
    s1 = token_of(r_s1)
    s2 = token_of(r_s2)
    admin2 = token_of(r_admin2)
    ok_login = all([
        r_admin.get("status") == 200 and user_of(r_admin).get("roleCode") == "LAB_ADMIN",
        r_teacher.get("status") == 200 and user_of(r_teacher).get("roleCode") == "TEACHER",
        r_s1.get("status") == 200 and user_of(r_s1).get("roleCode") == "STUDENT",
        r_s2.get("status") == 200 and user_of(r_s2).get("roleCode") == "STUDENT",
        bool(admin and teacher and s1 and s2),
    ])
    record("AUTH-01", "三类角色正确登录", "各角色登录成功并返回正确 roleCode", ok_login,
           f"admin={user_of(r_admin).get('roleCode')} teacher={user_of(r_teacher).get('roleCode')} s1={user_of(r_s1).get('roleCode')}",
           evidence=json.dumps({"admin_code": code_of(r_admin), "teacher_code": code_of(r_teacher)}, ensure_ascii=False))
    if not ok_login:
        print("FATAL: login failed, abort")
        write_reports(t0)
        return

    assert admin and teacher and s1 and s2

    # baseline stocks
    for cid in (1, 2, 3, 4):
        c = get_consumable(admin, cid)
        baseline_stocks[cid] = float(c.get("stockQty") or 0)

    # protect check
    prot = http("GET", "/reservations?page=1&size=100&equipmentId=5", token=admin)
    plist = (data_of(prot) or {}).get("list") or []
    prot_ok = any(x.get("reservationNo") == PROTECTED_NO and x.get("status") == "COMPLETED" for x in plist)
    record("PRE-01", "确认保护预约存在且 COMPLETED", f"{PROTECTED_NO} COMPLETED 存在", prot_ok,
           f"found={prot_ok}", evidence=PROTECTED_NO)

    # ---------- AUTH-02 ----------
    bad_pw = login("S2026001", "WrongPass!")
    empty = http("POST", "/auth/login", body={"username": "", "password": PASSWORD})
    nouser = login("no_such_user_tc", PASSWORD)
    same_msg = msg_of(bad_pw) == msg_of(nouser)
    auth02 = (
        bad_pw.get("status") == 401 and code_of(bad_pw) == 40103
        and nouser.get("status") == 401 and code_of(nouser) == 40103
        and empty.get("status") == 400
        and same_msg
    )
    record("AUTH-02", "错误/空/不存在账号登录失败", "40103 同文案；空账号 400", auth02,
           f"bad={bad_pw.get('status')}/{code_of(bad_pw)} empty={empty.get('status')} nouser={nouser.get('status')} same_msg={same_msg} msg={msg_of(bad_pw)}")

    # ---------- AUTH-03 ----------
    u1 = http("GET", "/equipment")
    u2 = http("POST", "/reservations", body={"equipmentId": 1, "startTime": "2027-01-08 09:00:00", "endTime": "2027-01-08 10:00:00"})
    u3 = http("GET", "/users")
    auth03 = all(x.get("status") == 401 for x in (u1, u2, u3))
    record("AUTH-03", "未登录访问业务接口", "全部 401", auth03,
           f"equipment={u1.get('status')} reservations={u2.get('status')} users={u3.get('status')}")

    # ---------- AUTH-04 student forbidden ----------
    s_calls = [
        ("POST", "/equipment", {"equipmentCode": "X", "equipmentName": "x", "labId": 1}),
        ("POST", "/reservations/1/audit", {"action": "APPROVE"}),
        ("POST", "/stock/in", {"consumableId": 1, "quantity": 1}),
        ("POST", "/stock/out", {"consumableId": 1, "quantity": 1, "receiverId": 4}),
        ("GET", "/users", None),
        ("GET", "/stock/warnings", None),
        ("GET", "/statistics/equipment-utilization?startDate=2026-12-01&endDate=2026-12-27", None),
    ]
    s_stats = []
    for method, path, body in s_calls:
        rr = http(method, path, token=s1, body=body)
        s_stats.append((path, rr.get("status"), code_of(rr)))
    auth04 = all(st == 403 for _, st, _ in s_stats)
    record("AUTH-04", "学生越权接口", "全部 403", auth04, str(s_stats))

    # ---------- AUTH-05 teacher ----------
    t_forbid = [
        ("POST", "/equipment", {"equipmentCode": "X", "equipmentName": "x", "labId": 1}),
        ("POST", "/reservations/1/audit", {"action": "APPROVE"}),
        ("POST", "/stock/in", {"consumableId": 1, "quantity": 1}),
        ("GET", "/users", None),
    ]
    t_stats = []
    for method, path, body in t_forbid:
        rr = http(method, path, token=teacher, body=body)
        t_stats.append((path, rr.get("status")))
    t_stat_ok = http("GET", "/statistics/equipment-utilization?startDate=2026-12-01&endDate=2026-12-27", token=teacher)
    auth05 = all(st == 403 for _, st in t_stats) and t_stat_ok.get("status") == 200
    record("AUTH-05", "教师越权但统计可读", "管理接口403；统计200", auth05,
           f"forbid={t_stats} stats={t_stat_ok.get('status')}")

    # ---------- AUTH-06 ----------
    # find a reservation not belonging to S2026001
    all_res = http("GET", "/reservations?page=1&size=50", token=admin)
    other = None
    for x in (data_of(all_res) or {}).get("list") or []:
        if x.get("applicantId") not in (4, None) and x.get("applicantName") != "赵同学":
            other = x
            break
        if x.get("applicantId") == 5:  # S2026002
            other = x
            break
    if not other:
        # create one as S2026002 then s1 tries access
        slot = next_free_slot(2, s2, now_local() + timedelta(hours=2))
        if slot:
            cr = http("POST", "/reservations", token=s2, body={
                "equipmentId": 2, "startTime": fmt(slot[0]), "endTime": fmt(slot[1]),
                "purpose": f"{MARK} AUTH-06 other",
            })
            track_res(cr, "S2026002")
            other = data_of(cr)
    auth06 = False
    auth06_actual = "no other reservation"
    if other and other.get("id"):
        dtl = http("GET", f"/reservations/{other['id']}", token=s1)
        can = http("POST", f"/reservations/{other['id']}/cancel", token=s1, body={"reason": "x"})
        auth06 = dtl.get("status") == 403 and can.get("status") == 403
        auth06_actual = f"detail={dtl.get('status')} cancel={can.get('status')} otherNo={other.get('reservationNo')}"
    record("AUTH-06", "学生访问他人预约", "详情与取消均 403", auth06, auth06_actual)

    # ---------- AUTH-07 ----------
    tmp = login("S2026002")
    tmp_tok = token_of(tmp)
    lo = http("POST", "/auth/logout", token=tmp_tok)
    me = http("GET", "/auth/me", token=tmp_tok)
    auth07 = lo.get("status") == 200 and me.get("status") == 401
    record("AUTH-07", "退出后令牌失效", "logout 200；me 401", auth07, f"logout={lo.get('status')} me={me.get('status')}/{code_of(me)}")
    # re-login s2
    r_s2 = login("S2026002")
    s2 = token_of(r_s2)

    # ---------- AUTH-08 ----------
    perms_s = set((data_of(r_s1) or {}).get("permissions") or [])
    perms_t = set((data_of(r_teacher) or {}).get("permissions") or [])
    perms_a = set((data_of(r_admin) or {}).get("permissions") or [])
    menus_txt = FRONTEND_MENUS.read_text(encoding="utf-8") if FRONTEND_MENUS.exists() else ""
    router_txt = FRONTEND_ROUTER.read_text(encoding="utf-8") if FRONTEND_ROUTER.exists() else ""
    auth08 = (
        "reservation:audit" not in perms_s and "user:manage" not in perms_s and "stock:in" not in perms_s
        and "reservation:audit" not in perms_t and "stats:view" in perms_t
        and "reservation:audit" in perms_a and "user:manage" in perms_a
        and "permission:" in menus_txt and "admin/audit" in router_txt and "permission:" in router_txt
    )
    record("AUTH-08", "权限码与前端菜单/路由配置一致", "角色权限与路由守卫配置匹配", auth08,
           f"s_has_audit={'reservation:audit' in perms_s} t_stats={'stats:view' in perms_t} a_audit={'reservation:audit' in perms_a}")

    # ---------- DEV ----------
    eq_code = f"EQ-TC-{int(time.time()) % 1000000}"
    create_eq = http("POST", "/equipment", token=admin, body={
        "equipmentCode": eq_code,
        "equipmentName": f"{MARK} 测试设备",
        "model": "TC-MODEL",
        "labId": 1,
        "location": "TC-LOC",
        "description": f"{MARK} created for formal test",
    })
    eq = data_of(create_eq) or {}
    eq_id = eq.get("id")
    if eq_id:
        created_equipment_ids.append(eq_id)
    record("DEV-01", "管理员新增设备", "201 且列表可见",
           create_eq.get("status") == 201 and bool(eq_id),
           f"status={create_eq.get('status')} id={eq_id} code={eq_code} msg={msg_of(create_eq)}")

    if eq_id:
        upd = http("PUT", f"/equipment/{eq_id}", token=admin, body={
            "equipmentCode": eq_code,
            "equipmentName": f"{MARK} 测试设备改",
            "model": "TC-MODEL-2",
            "labId": 1,
            "location": "TC-LOC-2",
            "dailyOpenHours": 12,
            "description": f"{MARK} updated",
        })
        ud = data_of(upd) or {}
        record("DEV-02", "修改设备信息", "200 且字段更新",
               upd.get("status") == 200 and ud.get("location") == "TC-LOC-2" and ud.get("equipmentName") == f"{MARK} 测试设备改",
               f"status={upd.get('status')} loc={ud.get('location')} name={ud.get('equipmentName')}")

        dis = http("PUT", f"/equipment/{eq_id}/status", token=admin, body={"status": "DISABLED"})
        # try book disabled
        slot_try = round_half_up(now_local() + timedelta(days=1)).replace(hour=9, minute=0)
        book_dis = http("POST", "/reservations", token=s1, body={
            "equipmentId": eq_id,
            "startTime": fmt(slot_try),
            "endTime": fmt(slot_try + timedelta(hours=1)),
            "purpose": f"{MARK} book disabled",
        })
        # expect fail
        record("DEV-03", "停用设备不可新预约", "预约失败",
               book_dis.get("status") in (409, 400, 404) and code_of(book_dis) != 0,
               f"disable={dis.get('status')} book={book_dis.get('status')}/{code_of(book_dis)} {msg_of(book_dis)}")
        # re-enable then disable again for cleanup via delete if possible — keep DISABLED for delete attempt later
    else:
        record("DEV-02", "修改设备信息", "200 且字段更新", False, "skipped no equipment")
        record("DEV-03", "停用设备不可新预约", "预约失败", False, "skipped no equipment")

    miss = http("POST", "/equipment", token=admin, body={"equipmentName": "x", "labId": 1})
    dup = http("POST", "/equipment", token=admin, body={
        "equipmentCode": "EQ-0001", "equipmentName": "dup", "labId": 1,
    })
    record("DEV-04", "非法输入/编号重复", "缺字段400；重复409",
           miss.get("status") == 400 and dup.get("status") == 409,
           f"miss={miss.get('status')} dup={dup.get('status')}/{code_of(dup)}")

    s_create = http("POST", "/equipment", token=s1, body={
        "equipmentCode": f"EQ-TC-S-{int(time.time())}", "equipmentName": "x", "labId": 1,
    })
    t_create = http("POST", "/equipment", token=teacher, body={
        "equipmentCode": f"EQ-TC-T-{int(time.time())}", "equipmentName": "x", "labId": 1,
    })
    s_list = http("GET", "/equipment?page=1&size=5", token=s1)
    record("DEV-05", "学生教师不能增删改设备但可查看", "创建403；列表200",
           s_create.get("status") == 403 and t_create.get("status") == 403 and s_list.get("status") == 200,
           f"s={s_create.get('status')} t={t_create.get('status')} list={s_list.get('status')}")

    # ---------- RSV / CONF helpers ----------
    # Prefer EQ-0003 (id=3) which has fewer future occupying bookings
    EQ_A = 3  # 示波器
    EQ_B = 2  # 交换机
    EQ_C = 1  # 路由器 — careful with demo occupancy on 2027-01-04

    def book(tok: str, eqid: int, start: datetime, end: datetime, purpose: str, who: str):
        resp = http("POST", "/reservations", token=tok, body={
            "equipmentId": eqid,
            "startTime": fmt(start),
            "endTime": fmt(end),
            "purpose": purpose,
        })
        track_res(resp, who)
        return resp

    # Find free slots
    slot1 = next_free_slot(EQ_A, s1, now_local() + timedelta(hours=3), 60)
    if not slot1:
        slot1 = next_free_slot(EQ_A, s1, now_local() + timedelta(days=1), 60)
    assert slot1, "no free slot for RSV"
    s_start, s_end = slot1

    rsv01 = book(s1, EQ_A, s_start, s_end, f"{MARK} RSV-01 student", "S2026001")
    d01 = data_of(rsv01) or {}
    record("RSV-01", "学生提交预约", "201 PENDING",
           rsv01.get("status") == 201 and d01.get("status") == "PENDING",
           f"status={rsv01.get('status')} resStatus={d01.get('status')} no={d01.get('reservationNo')}")

    slot2 = next_free_slot(EQ_A, teacher, s_end + timedelta(minutes=30), 60)
    if slot2:
        eq_for_t = EQ_A
        st2, en2 = slot2
    else:
        slot2 = next_free_slot(EQ_B, teacher, now_local() + timedelta(hours=4), 60)
        if slot2:
            eq_for_t = EQ_B
            st2, en2 = slot2
        else:
            eq_for_t = EQ_B
            st2 = round_half_up(now_local() + timedelta(days=2)).replace(hour=9, minute=0)
            en2 = st2 + timedelta(hours=1)
    rsv02 = book(teacher, eq_for_t, st2, en2, f"{MARK} RSV-02 teacher", "T2026001")
    d02 = data_of(rsv02) or {}
    record("RSV-02", "教师提交预约", "201 PENDING",
           rsv02.get("status") == 201 and d02.get("status") == "PENDING",
           f"status={rsv02.get('status')} resStatus={d02.get('status')} no={d02.get('reservationNo')}")

    # RSV-03 illegal
    past = book(s1, EQ_B, now_local() - timedelta(hours=2), now_local() - timedelta(hours=1), f"{MARK} past", "S2026001")
    bad_order = book(s1, EQ_B, st2, st2, f"{MARK} zero dur", "S2026001")
    # end <= start with 30min equal
    end_before = http("POST", "/reservations", token=s1, body={
        "equipmentId": EQ_B,
        "startTime": fmt(st2 + timedelta(hours=2)),
        "endTime": fmt(st2 + timedelta(hours=1)),
        "purpose": f"{MARK} end before",
    })
    far = round_half_up(now_local() + timedelta(days=16)).replace(hour=9, minute=0)
    too_far = book(s1, EQ_B, far, far + timedelta(hours=1), f"{MARK} too far", "S2026001")
    # non half-hour
    non_half = http("POST", "/reservations", token=s1, body={
        "equipmentId": EQ_B,
        "startTime": fmt((now_local() + timedelta(days=3)).replace(hour=9, minute=10, second=0, microsecond=0)),
        "endTime": fmt((now_local() + timedelta(days=3)).replace(hour=10, minute=10, second=0, microsecond=0)),
        "purpose": f"{MARK} nonhalf",
    })
    rsv03 = all(x.get("status") in (400, 409) for x in (past, bad_order, end_before, too_far, non_half))
    record("RSV-03", "非法时间提交失败", "均失败", rsv03,
           f"past={past.get('status')}/{code_of(past)} order={bad_order.get('status')} endb={end_before.get('status')} far={too_far.get('status')} nonhalf={non_half.get('status')}")

    # RSV-04 mine only
    mine = http("GET", "/reservations/mine?page=1&size=100", token=s1)
    mine_list = (data_of(mine) or {}).get("list") or []
    only_self = all(x.get("applicantId") == 4 or x.get("applicantName") == "赵同学" for x in mine_list)
    record("RSV-04", "申请人只能看到本人预约", "mine 均为本人", mine.get("status") == 200 and only_self,
           f"count={len(mine_list)} only_self={only_self}")

    # RSV-05 cancel pending by self
    cancel_target = d01 if d01.get("id") else None
    if cancel_target:
        c5 = http("POST", f"/reservations/{cancel_target['id']}/cancel", token=s1, body={"reason": f"{MARK} RSV-05"})
        d5 = data_of(c5) or {}
        # rebook same slot to prove released
        rebook = book(s1, EQ_A, s_start, s_end, f"{MARK} RSV-05 rebook", "S2026001")
        record("RSV-05", "本人取消待审核后可再约", "取消成功且同槽可再约",
               c5.get("status") == 200 and d5.get("status") == "CANCELLED" and rebook.get("status") == 201,
               f"cancel={c5.get('status')} rebook={rebook.get('status')} no={ (data_of(rebook) or {}).get('reservationNo')}")
        # cancel rebook for cleanliness later via list
        rsv05_rebook_id = (data_of(rebook) or {}).get("id")
    else:
        record("RSV-05", "本人取消待审核后可再约", "取消成功且同槽可再约", False, "no RSV-01 id")
        rsv05_rebook_id = None

    # ---------- CONF ----------
    # Use a dedicated day/slot on EQ_B far from demo: day+5 16:00
    base_day = (now_local() + timedelta(days=5)).replace(hour=16, minute=0, second=0, microsecond=0)
    # ensure free
    while True:
        chk = http("POST", "/reservations/conflict-check", token=s1, body={
            "equipmentId": EQ_B, "startTime": fmt(base_day), "endTime": fmt(base_day + timedelta(hours=1)),
        })
        if (data_of(chk) or {}).get("available"):
            break
        base_day += timedelta(minutes=30)
        if base_day.hour >= 20:
            base_day = (base_day + timedelta(days=1)).replace(hour=16, minute=0)

    anchor = book(s1, EQ_B, base_day, base_day + timedelta(hours=1), f"{MARK} CONF anchor", "S2026001")
    ad = data_of(anchor) or {}
    anchor_id = ad.get("id")

    same = book(s2, EQ_B, base_day, base_day + timedelta(hours=1), f"{MARK} CONF-01 same", "S2026002")
    record("CONF-01", "完全相同时段第二次拒绝", "409 冲突",
           same.get("status") == 409 and code_of(same) in (43004, 40900, 43004),
           f"status={same.get('status')} code={code_of(same)} msg={msg_of(same)}")

    partial = book(s2, EQ_B, base_day + timedelta(minutes=30), base_day + timedelta(hours=1, minutes=30), f"{MARK} CONF-02 partial", "S2026002")
    record("CONF-02", "部分重叠拒绝", "409",
           partial.get("status") == 409,
           f"status={partial.get('status')} code={code_of(partial)} msg={msg_of(partial)}")

    abut = book(s2, EQ_B, base_day + timedelta(hours=1), base_day + timedelta(hours=2), f"{MARK} CONF-03 abut", "S2026002")
    record("CONF-03", "首尾相接成功", "201",
           abut.get("status") == 201,
           f"status={abut.get('status')} no={(data_of(abut) or {}).get('reservationNo')} msg={msg_of(abut)}")

    disjoint = book(teacher, EQ_B, base_day + timedelta(hours=3), base_day + timedelta(hours=4), f"{MARK} CONF-04 disjoint", "T2026001")
    record("CONF-04", "完全不重叠成功", "201",
           disjoint.get("status") == 201,
           f"status={disjoint.get('status')} no={(data_of(disjoint) or {}).get('reservationNo')}")

    other_eq = book(s2, EQ_A, base_day, base_day + timedelta(hours=1), f"{MARK} CONF-05 other eq", "S2026002")
    record("CONF-05", "不同设备同时段均可", "201",
           other_eq.get("status") == 201,
           f"status={other_eq.get('status')} no={(data_of(other_eq) or {}).get('reservationNo')}")

    # CONF-06 reject then rebook
    if abut.get("status") == 201:
        aid = (data_of(abut) or {}).get("id")
        rj = reject_res(admin, aid)
        re_abut = book(s2, EQ_B, base_day + timedelta(hours=1), base_day + timedelta(hours=2), f"{MARK} CONF-06 rebook", "S2026002")
        record("CONF-06", "驳回后时段可再约", "驳回200且再约201",
               rj.get("status") == 200 and re_abut.get("status") == 201,
               f"reject={rj.get('status')} rebook={re_abut.get('status')}")
    else:
        record("CONF-06", "驳回后时段可再约", "驳回200且再约201", False, "abut failed")

    # CONF-07: after conflict, occupying count for that slot should remain 1 (anchor)
    occ = http("GET", f"/equipment/{EQ_B}/occupancy?date={base_day.strftime('%Y-%m-%d')}", token=admin)
    occupied = (data_of(occ) or {}).get("occupied") or []
    overlap_count = 0
    for o in occupied:
        os_ = datetime.strptime(o["startTime"], "%Y-%m-%d %H:%M:%S")
        oe = datetime.strptime(o["endTime"], "%Y-%m-%d %H:%M:%S")
        bs = base_day.replace(tzinfo=None)
        be = (base_day + timedelta(hours=1)).replace(tzinfo=None)
        if os_ < be and bs < oe:
            overlap_count += 1
    record("CONF-07", "冲突拒绝不新增有效占用", "锚定时段占用条数为1",
           overlap_count == 1 and same.get("status") == 409,
           f"overlap_count={overlap_count}")

    # RSV-06 using cancel of anchor later — after cancel, same slot bookable
    if anchor_id:
        # approve? cancel pending is enough
        # keep anchor for concurrent? we'll cancel after CONC on different slots
        pass

    # ---------- AUD ----------
    # create fresh for audit
    aud_slot = next_free_slot(EQ_A, s1, now_local() + timedelta(days=3), 60)
    if not aud_slot:
        aud_slot = (base_day + timedelta(days=2), base_day + timedelta(days=2, hours=1))
    aud_book = book(s1, EQ_A, aud_slot[0], aud_slot[1], f"{MARK} AUD-01", "S2026001")
    aud_id = (data_of(aud_book) or {}).get("id")
    appr = http("POST", f"/reservations/{aud_id}/audit", token=admin, body={"action": "APPROVE", "comment": f"{MARK} approve"}) if aud_id else {"status": 0}
    record("AUD-01", "管理员审核通过", "200 APPROVED",
           appr.get("status") == 200 and (data_of(appr) or {}).get("status") == "APPROVED",
           f"book={aud_book.get('status')} audit={appr.get('status')} status={(data_of(appr) or {}).get('status')}")

    aud2_slot = next_free_slot(EQ_A, s2, aud_slot[1] + timedelta(minutes=30), 60) or (
        aud_slot[0] + timedelta(hours=3), aud_slot[0] + timedelta(hours=4)
    )
    aud2 = book(s2, EQ_A, aud2_slot[0], aud2_slot[1], f"{MARK} AUD-02", "S2026002")
    aud2_id = (data_of(aud2) or {}).get("id")
    rej = http("POST", f"/reservations/{aud2_id}/audit", token=admin, body={"action": "REJECT", "comment": f"{MARK} reject reason"}) if aud2_id else {"status": 0}
    # rebook same
    re_aud2 = book(s1, EQ_A, aud2_slot[0], aud2_slot[1], f"{MARK} AUD-02 rebook", "S2026001")
    record("AUD-02", "驳回释放时段", "驳回200且可再约",
           rej.get("status") == 200 and (data_of(rej) or {}).get("status") == "REJECTED" and re_aud2.get("status") == 201,
           f"reject={rej.get('status')} rebook={re_aud2.get('status')}")

    # AUD-03 re-audit approved
    re_audit = http("POST", f"/reservations/{aud_id}/audit", token=admin, body={"action": "APPROVE", "comment": "x"}) if aud_id else {"status": 0}
    record("AUD-03", "终态再审核失败", "409",
           re_audit.get("status") == 409,
           f"status={re_audit.get('status')} code={code_of(re_audit)} msg={msg_of(re_audit)}")

    # AUD-04
    a_s = http("POST", f"/reservations/{aud_id}/audit", token=s1, body={"action": "APPROVE"}) if aud_id else {"status": 0}
    a_t = http("POST", f"/reservations/{aud_id}/audit", token=teacher, body={"action": "APPROVE"}) if aud_id else {"status": 0}
    record("AUD-04", "学生教师不能审核", "403",
           a_s.get("status") == 403 and a_t.get("status") == 403,
           f"s={a_s.get('status')} t={a_t.get('status')}")

    # AUD-05 visible to applicant
    dtl = http("GET", f"/reservations/{aud_id}", token=s1) if aud_id else {"status": 0}
    dd = data_of(dtl) or {}
    record("AUD-05", "申请人可见审核结果", "详情为 APPROVED 且有审核信息",
           dtl.get("status") == 200 and dd.get("status") == "APPROVED",
           f"status={dd.get('status')} reviewedAt={dd.get('reviewedAt')} comment={dd.get('reviewComment')}")

    # RSV-06: cancel approved aud_id and rebook
    if aud_id:
        can_ap = http("POST", f"/reservations/{aud_id}/cancel", token=s1, body={"reason": f"{MARK} RSV-06"})
        reb = book(s1, EQ_A, aud_slot[0], aud_slot[1], f"{MARK} RSV-06 rebook", "S2026001")
        record("RSV-06", "取消已通过后可再约", "取消200且再约201",
               can_ap.get("status") == 200 and reb.get("status") == 201,
               f"cancel={can_ap.get('status')} rebook={reb.get('status')}")
    else:
        record("RSV-06", "取消已通过后可再约", "取消200且再约201", False, "no aud_id")

    # ---------- CONC ----------
    conc_day = (now_local() + timedelta(days=6)).replace(hour=10, minute=0, second=0, microsecond=0)
    # ensure free on EQ_A
    for _ in range(20):
        chk = http("POST", "/reservations/conflict-check", token=s1, body={
            "equipmentId": EQ_A, "startTime": fmt(conc_day), "endTime": fmt(conc_day + timedelta(hours=1)),
        })
        if (data_of(chk) or {}).get("available"):
            break
        conc_day += timedelta(hours=1)
        if conc_day.hour >= 18:
            conc_day = (conc_day + timedelta(days=1)).replace(hour=10, minute=0)

    def parallel_book(tok: str, eqid: int, start: datetime, end: datetime, purpose: str):
        return http("POST", "/reservations", token=tok, body={
            "equipmentId": eqid, "startTime": fmt(start), "endTime": fmt(end), "purpose": purpose,
        })

    # CONC-01 two users
    barrier = threading.Barrier(2)
    outs: List[Dict[str, Any]] = [None, None]  # type: ignore

    def worker(i: int, tok: str):
        barrier.wait(timeout=30)
        outs[i] = parallel_book(tok, EQ_A, conc_day, conc_day + timedelta(hours=1), f"{MARK} CONC-01 u{i}")

    ths = [threading.Thread(target=worker, args=(0, s1)), threading.Thread(target=worker, args=(1, s2))]
    for th in ths:
        th.start()
    for th in ths:
        th.join(timeout=60)
    for o in outs:
        if o:
            track_res(o, "CONC")
    success = [o for o in outs if o and o.get("status") == 201]
    fail = [o for o in outs if o and o.get("status") != 201]
    record("CONC-01", "两人同时提交同设备同时段", "恰1成功1失败",
           len(success) == 1 and len(fail) == 1,
           f"success={len(success)} fail={len(fail)} statuses={[o.get('status') for o in outs]} codes={[code_of(o) for o in outs]}")

    # cleanup the successful one for next tests on same? use new slot for CONC-02
    for o in success:
        rid = (data_of(o) or {}).get("id")
        if rid:
            cancel_res(admin, None, rid, True)

    # CONC-02 10 concurrent — need more tokens: reuse logins, same two users alternating is ok but better 10 parallel with same two alternating tokens still concurrent requests
    conc2_day = conc_day + timedelta(hours=2)
    tokens_cycle = [s1, s2, teacher, s1, s2, teacher, s1, s2, teacher, s1]
    barrier2 = threading.Barrier(10)
    outs2: List[Optional[Dict[str, Any]]] = [None] * 10

    def worker2(i: int):
        barrier2.wait(timeout=30)
        outs2[i] = parallel_book(tokens_cycle[i], EQ_A, conc2_day, conc2_day + timedelta(hours=1), f"{MARK} CONC-02 #{i}")

    ths2 = [threading.Thread(target=worker2, args=(i,)) for i in range(10)]
    for th in ths2:
        th.start()
    for th in ths2:
        th.join(timeout=90)
    for o in outs2:
        if o:
            track_res(o, "CONC2")
    succ2 = [o for o in outs2 if o and o.get("status") == 201]
    record("CONC-02", "10并发同设备同时段", "恰1成功",
           len(succ2) == 1,
           f"success={len(succ2)} statuses={[o.get('status') if o else None for o in outs2]}")

    # CONC-04 verify occupancy
    occ2 = http("GET", f"/equipment/{EQ_A}/occupancy?date={conc2_day.strftime('%Y-%m-%d')}", token=admin)
    occupied2 = (data_of(occ2) or {}).get("occupied") or []
    cnt2 = 0
    for o in occupied2:
        os_ = datetime.strptime(o["startTime"], "%Y-%m-%d %H:%M:%S")
        oe = datetime.strptime(o["endTime"], "%Y-%m-%d %H:%M:%S")
        bs = conc2_day.replace(tzinfo=None)
        be = (conc2_day + timedelta(hours=1)).replace(tzinfo=None)
        if os_ < be and bs < oe:
            cnt2 += 1
    record("CONC-04", "并发后占用条数核对", "占用=1 且与成功数一致",
           cnt2 == 1 and len(succ2) == 1,
           f"occupying={cnt2} success={len(succ2)}")

    for o in succ2:
        rid = (data_of(o) or {}).get("id")
        if rid:
            cancel_res(admin, None, rid, True)

    # CONC-03 overlapping concurrent different starts
    c3a = conc2_day + timedelta(hours=3)
    c3b = c3a + timedelta(minutes=30)
    barrier3 = threading.Barrier(2)
    outs3: List[Optional[Dict[str, Any]]] = [None, None]

    def w3(i: int, tok: str, st: datetime, en: datetime):
        barrier3.wait(timeout=30)
        outs3[i] = parallel_book(tok, EQ_A, st, en, f"{MARK} CONC-03 #{i}")

    ths3 = [
        threading.Thread(target=w3, args=(0, s1, c3a, c3a + timedelta(hours=1))),
        threading.Thread(target=w3, args=(1, s2, c3b, c3b + timedelta(hours=1))),
    ]
    for th in ths3:
        th.start()
    for th in ths3:
        th.join(timeout=60)
    for o in outs3:
        if o:
            track_res(o, "CONC3")
    succ3 = [o for o in outs3 if o and o.get("status") == 201]
    # verify no overlap among successful
    intervals = []
    for o in succ3:
        d = data_of(o) or {}
        intervals.append((d.get("startTime"), d.get("endTime"), d.get("id")))
    overlap_fail = False
    for i in range(len(intervals)):
        for j in range(i + 1, len(intervals)):
            a1 = datetime.strptime(intervals[i][0], "%Y-%m-%d %H:%M:%S")
            a2 = datetime.strptime(intervals[i][1], "%Y-%m-%d %H:%M:%S")
            b1 = datetime.strptime(intervals[j][0], "%Y-%m-%d %H:%M:%S")
            b2 = datetime.strptime(intervals[j][1], "%Y-%m-%d %H:%M:%S")
            if a1 < b2 and b1 < a2:
                overlap_fail = True
    record("CONC-03", "并发部分重叠最终不重叠", "成功预约互不重叠且成功数≤1（重叠场景）",
           (len(succ3) == 1 and not overlap_fail) or (len(succ3) == 0),
           f"success={len(succ3)} intervals={intervals} statuses={[o.get('status') if o else None for o in outs3]}")
    # Note: for partial overlap, at most one should succeed
    if not (len(succ3) <= 1 and not overlap_fail):
        # mark more clearly — already recorded
        pass
    for o in succ3:
        rid = (data_of(o) or {}).get("id")
        if rid:
            cancel_res(admin, None, rid, True)

    # CONC-05 different equipment same time
    c5_time = conc2_day + timedelta(hours=5)
    if c5_time.hour >= 20:
        c5_time = (c5_time + timedelta(days=1)).replace(hour=11, minute=0)
    barrier5 = threading.Barrier(2)
    outs5: List[Optional[Dict[str, Any]]] = [None, None]

    def w5(i: int, tok: str, eqid: int):
        barrier5.wait(timeout=30)
        outs5[i] = parallel_book(tok, eqid, c5_time, c5_time + timedelta(hours=1), f"{MARK} CONC-05 eq{eqid}")

    ths5 = [
        threading.Thread(target=w5, args=(0, s1, EQ_A)),
        threading.Thread(target=w5, args=(1, s2, EQ_B)),
    ]
    for th in ths5:
        th.start()
    for th in ths5:
        th.join(timeout=60)
    for o in outs5:
        if o:
            track_res(o, "CONC5")
    succ5 = [o for o in outs5 if o and o.get("status") == 201]
    record("CONC-05", "并发不同设备同时段", "全部成功",
           len(succ5) == 2,
           f"success={len(succ5)} statuses={[o.get('status') if o else None for o in outs5]}")
    for o in succ5:
        rid = (data_of(o) or {}).get("id")
        if rid:
            cancel_res(admin, None, rid, True)

    # ---------- USE ----------
    # Need slot whose start is within window now: start-15m <= now <= start+30m
    now = now_local()
    # candidate starts: next half hours within next 30m, or previous half hour if still in window
    candidates = []
    base = round_half_up(now)
    for delta_min in (-30, 0, 30, 60):
        st = base + timedelta(minutes=delta_min)
        if st.hour < 8 or st.hour >= 22:
            continue
        window_open = st - timedelta(minutes=15)
        window_close = st + timedelta(minutes=30)
        if window_open <= now <= window_close and st > now - timedelta(minutes=30):
            # start must be bookable: start > now for NEW booking... If st <= now, cannot create new reservation!
            # So we can only book future starts. Window for start registration requires now >= start-15.
            # Intersection: start > now AND now >= start-15 => impossible!
            # Wait: start must be > now at booking time. Then to register start, need now >= start-15.
            # So after booking and approving, we need to wait until start-15, OR book a start that is within 15 minutes in the future.
            # If start = now+10min (rounded to half hour), and now is 13:18, next half is 13:30.
            # Book 13:30, approve immediately. Window opened at 13:15, so we can start usage immediately. Perfect.
            if st > now:
                candidates.append(st)

    use_ok = False
    use_actual = ""
    use_eq = EQ_B  # avoid EQ-0005
    # Never use EQ-0005 for 13:30-14:30
    for st in candidates:
        en = st + timedelta(minutes=30)
        if use_eq == 5 and st.hour == 13 and st.minute == 30:
            continue
        # check occupancy
        chk = http("POST", "/reservations/conflict-check", token=s1, body={
            "equipmentId": use_eq, "startTime": fmt(st), "endTime": fmt(en),
        })
        if not (data_of(chk) or {}).get("available"):
            # try EQ_A
            alt = EQ_A
            if alt == 5:
                continue
            chk2 = http("POST", "/reservations/conflict-check", token=s1, body={
                "equipmentId": alt, "startTime": fmt(st), "endTime": fmt(en),
            })
            if not (data_of(chk2) or {}).get("available"):
                continue
            use_eq = alt
        ub = book(s1, use_eq, st, en, f"{MARK} USE-01", "S2026001")
        uid = (data_of(ub) or {}).get("id")
        if ub.get("status") != 201 or not uid:
            use_actual = f"book failed {ub.get('status')} {msg_of(ub)}"
            continue
        uap = http("POST", f"/reservations/{uid}/audit", token=admin, body={"action": "APPROVE", "comment": f"{MARK} use"})
        if uap.get("status") != 200:
            use_actual = f"approve failed {uap.get('status')} {msg_of(uap)}"
            cancel_res(admin, None, uid, True)
            continue
        ust = http("POST", f"/reservations/{uid}/usage/start", token=admin, body={
            "conditionBefore": "NORMAL", "remark": f"{MARK} start",
        })
        if ust.get("status") != 201:
            use_actual = f"start failed {ust.get('status')} {code_of(ust)} {msg_of(ust)}"
            # try cancel if still approved — if IN_USE can't
            cancel_res(admin, None, uid, True)
            continue
        # USE-03 duplicate start
        dup_start = http("POST", f"/reservations/{uid}/usage/start", token=admin, body={"conditionBefore": "NORMAL"})
        record("USE-03", "重复开始登记拒绝", "409",
               dup_start.get("status") == 409,
               f"status={dup_start.get('status')} code={code_of(dup_start)} msg={msg_of(dup_start)}")

        ufin = http("POST", f"/reservations/{uid}/usage/finish", token=admin, body={
            "conditionAfter": "NORMAL", "remark": f"{MARK} finish",
        })
        ufin_d = data_of(ufin) or {}
        # check reservation completed
        udtl = http("GET", f"/reservations/{uid}", token=admin)
        ustatus = (data_of(udtl) or {}).get("status")
        use_ok = ufin.get("status") == 200 and ustatus == "COMPLETED"
        use_actual = f"eq={use_eq} slot={fmt(st)}-{fmt(en)} start={ust.get('status')} finish={ufin.get('status')} final={ustatus} no={(data_of(udtl) or {}).get('reservationNo')}"
        if use_ok:
            completed_leftovers.append((data_of(udtl) or {}).get("reservationNo") or str(uid))
            cleanup_notes.append(f"USE-01 leftover COMPLETED {(data_of(udtl) or {}).get('reservationNo')} occupies {fmt(st)}-{fmt(en)} on equipment {use_eq}; cannot cancel by design")
        # USE-05 query
        ulist = http("GET", f"/usage-records?page=1&size=20", token=admin)
        record("USE-05", "使用记录可查询", "200 且列表含本记录或总数>=1",
               ulist.get("status") == 200 and ((data_of(ulist) or {}).get("total") or 0) >= 1,
               f"status={ulist.get('status')} total={(data_of(ulist) or {}).get('total')}")
        break
    else:
        record("USE-03", "重复开始登记拒绝", "409", False, "USE-01 setup failed, skipped")
        record("USE-05", "使用记录可查询", "200", False, "USE-01 setup failed, skipped")

    record("USE-01", "管理员开始+结束使用登记", "COMPLETED 并生成使用记录", use_ok, use_actual)

    # USE-02 pending cannot start
    pend_slot = next_free_slot(EQ_B, s1, now_local() + timedelta(days=4), 30)
    if pend_slot:
        pb = book(s1, EQ_B, pend_slot[0], pend_slot[1], f"{MARK} USE-02 pending", "S2026001")
        pid = (data_of(pb) or {}).get("id")
        pst = http("POST", f"/reservations/{pid}/usage/start", token=admin, body={}) if pid else {"status": 0}
        record("USE-02", "非已通过不能开始使用", "409",
               pst.get("status") == 409,
               f"status={pst.get('status')} code={code_of(pst)} msg={msg_of(pst)}")
    else:
        record("USE-02", "非已通过不能开始使用", "409", False, "no slot")

    # USE-04 student/teacher forbidden
    # use any approved if exists, else 403 still on random id maybe 404 — create approved far future and try
    far_slot = next_free_slot(EQ_B, s1, now_local() + timedelta(days=7), 30)
    if far_slot:
        fb = book(s1, EQ_B, far_slot[0], far_slot[1], f"{MARK} USE-04", "S2026001")
        fid = (data_of(fb) or {}).get("id")
        http("POST", f"/reservations/{fid}/audit", token=admin, body={"action": "APPROVE", "comment": f"{MARK}"})
        fs = http("POST", f"/reservations/{fid}/usage/start", token=s1, body={})
        ft = http("POST", f"/reservations/{fid}/usage/start", token=teacher, body={})
        record("USE-04", "学生教师不能使用登记", "403",
               fs.get("status") == 403 and ft.get("status") == 403,
               f"s={fs.get('status')} t={ft.get('status')}")
        cancel_res(admin, None, fid, True)
    else:
        record("USE-04", "学生教师不能使用登记", "403", False, "no slot")

    # ---------- STK ----------
    # Use CM-0001 (id=1) stock 10 threshold 2 — safe for in/out reverse
    c1_before = get_consumable(admin, 1)
    stock_before = float(c1_before.get("stockQty") or 0)

    inn = http("POST", "/stock/in", token=admin, body={
        "consumableId": 1, "quantity": 2, "source": "TC", "remark": f"{MARK} STK-01 in",
    })
    inn_d = data_of(inn) or {}
    inn_txn = (inn_d.get("transaction") or {}).get("id")
    if inn_txn:
        stock_txn_ids_to_reverse.append(inn_txn)
    record("STK-01", "入库库存增加", "201 且 stock+2",
           inn.get("status") == 201 and float(inn_d.get("stockQty") or 0) == stock_before + 2,
           f"status={inn.get('status')} stock={inn_d.get('stockQty')} before={stock_before}")

    out = http("POST", "/stock/out", token=admin, body={
        "consumableId": 1, "quantity": 1, "receiverId": 4, "purpose": f"{MARK} STK-02", "remark": f"{MARK} out",
    })
    out_d = data_of(out) or {}
    out_txn = (out_d.get("transaction") or {}).get("id")
    if out_txn:
        stock_txn_ids_to_reverse.append(out_txn)
    mid_stock = float(out_d.get("stockQty") or -1)
    record("STK-02", "合法出库", "201 库存减少1",
           out.get("status") == 201 and mid_stock == stock_before + 2 - 1,
           f"status={out.get('status')} stock={mid_stock}")

    # STK-03 insufficient — use CM-0004 small or request huge
    cur4 = float(get_consumable(admin, 4).get("stockQty") or 0)
    bad_out = http("POST", "/stock/out", token=admin, body={
        "consumableId": 4, "quantity": cur4 + 10, "receiverId": 4, "purpose": f"{MARK} STK-03", "remark": f"{MARK}",
    })
    after4 = float(get_consumable(admin, 4).get("stockQty") or 0)
    record("STK-03", "库存不足出库失败", "409 且库存不变",
           bad_out.get("status") == 409 and code_of(bad_out) == 45004 and after4 == cur4,
           f"status={bad_out.get('status')} code={code_of(bad_out)} stock {cur4}->{after4} msg={msg_of(bad_out)}")

    # STK-04 equal stock — use a temp path: in 1 to CM-0003, then out all of a known amount carefully
    # Better: create flow on CM-0001: remember we will reverse; for equal: out remaining of a dedicated in
    # Do: in 1.5 on consumable 3, out 1.5
    c3b = float(get_consumable(admin, 3).get("stockQty") or 0)
    in_eq = http("POST", "/stock/in", token=admin, body={"consumableId": 3, "quantity": 1.5, "remark": f"{MARK} STK-04 prep"})
    in_eq_txn = ((data_of(in_eq) or {}).get("transaction") or {}).get("id")
    cur3 = float((data_of(in_eq) or {}).get("stockQty") or 0)
    out_eq = http("POST", "/stock/out", token=admin, body={
        "consumableId": 3, "quantity": cur3, "receiverId": 5, "purpose": f"{MARK} STK-04 all", "remark": f"{MARK}",
    })
    out_eq_d = data_of(out_eq) or {}
    out_eq_txn = (out_eq_d.get("transaction") or {}).get("id")
    # Reverse out first then in to restore — actually reversing OUT adds stock back; reversing IN subtracts.
    # Final restore: reverse out_eq (stock -> cur3), reverse in_eq (stock -> c3b). Order: reverse OUT first, then IN.
    if out_eq_txn:
        stock_txn_ids_to_reverse.append(out_eq_txn)
    if in_eq_txn:
        stock_txn_ids_to_reverse.append(in_eq_txn)
    record("STK-04", "出库数量等于库存成功", "201 且库存为0",
           out_eq.get("status") == 201 and float(out_eq_d["stockQty"] if out_eq_d.get("stockQty") is not None else -1) == 0.0,
           f"status={out_eq.get('status')} stock={out_eq_d.get('stockQty')} emptied_from={cur3}")

    zero = http("POST", "/stock/out", token=admin, body={"consumableId": 1, "quantity": 0, "receiverId": 4})
    neg = http("POST", "/stock/out", token=admin, body={"consumableId": 1, "quantity": -1, "receiverId": 4})
    record("STK-05", "非法数量拒绝", "400",
           zero.get("status") == 400 and neg.get("status") == 400,
           f"zero={zero.get('status')} neg={neg.get('status')}")

    # STK-06 concurrent out exceeding stock on CM-0004
    # ensure stock known
    s4 = float(get_consumable(admin, 4).get("stockQty") or 0)
    # make stock small predictable: if s4>=2, out (s4-1) first? simpler: in 0 and concurrent out s4 each (two outs of s4)
    # Two parallel outs of quantity=s4 each => only one should succeed
    q = s4 if s4 > 0 else 1
    if s4 <= 0:
        http("POST", "/stock/in", token=admin, body={"consumableId": 4, "quantity": 1, "remark": f"{MARK} STK-06 prep"})
        # track? if we in, need reverse later — get txn from response
        # re-read
        q = float(get_consumable(admin, 4).get("stockQty") or 1)

    barrier_s = threading.Barrier(2)
    outs_s: List[Optional[Dict[str, Any]]] = [None, None]

    def ws(i: int):
        barrier_s.wait(timeout=30)
        outs_s[i] = http("POST", "/stock/out", token=admin, body={
            "consumableId": 4, "quantity": q, "receiverId": 4 if i == 0 else 5,
            "purpose": f"{MARK} STK-06 #{i}", "remark": f"{MARK} concurrent",
        })

    ths_s = [threading.Thread(target=ws, args=(0,)), threading.Thread(target=ws, args=(1,))]
    for th in ths_s:
        th.start()
    for th in ths_s:
        th.join(timeout=60)
    for o in outs_s:
        txn = ((data_of(o) or {}).get("transaction") or {}).get("id") if o else None
        if txn:
            stock_txn_ids_to_reverse.append(txn)
    succ_s = [o for o in outs_s if o and o.get("status") == 201]
    fail_s = [o for o in outs_s if o and o.get("status") != 201]
    stock4_after = float(get_consumable(admin, 4).get("stockQty") or 0)
    record("STK-06", "并发出库不使库存为负", "成功≤1 且库存>=0",
           len(succ_s) == 1 and len(fail_s) == 1 and stock4_after >= 0,
           f"success={len(succ_s)} fail={len(fail_s)} stock_after={stock4_after} q={q} statuses={[o.get('status') if o else None for o in outs_s]}")

    s_in = http("POST", "/stock/in", token=s1, body={"consumableId": 1, "quantity": 1})
    t_out = http("POST", "/stock/out", token=teacher, body={"consumableId": 1, "quantity": 1, "receiverId": 4})
    record("STK-07", "学生教师不能出入库", "403",
           s_in.get("status") == 403 and t_out.get("status") == 403,
           f"s_in={s_in.get('status')} t_out={t_out.get('status')}")

    tx = http("GET", "/stock/transactions?page=1&size=10", token=admin)
    record("STK-08", "流水可查询", "200 且有 list",
           tx.get("status") == 200 and isinstance((data_of(tx) or {}).get("list"), list),
           f"status={tx.get('status')} total={(data_of(tx) or {}).get('total')}")

    # ---------- WARN ----------
    # CM-0002 already warning (2<=3). WARN-02/01 use CM-0001 carefully.
    # Bring CM-0001 to equal threshold: threshold=2, set stock to 2 via outs — but then reverse.
    # Simpler approach for WARN-02: temporarily out until stock==threshold on CM-0001
    c1 = get_consumable(admin, 1)
    thr1 = float(c1.get("warningThreshold") or 0)
    stk1 = float(c1.get("stockQty") or 0)
    # reduce to threshold
    need_out = stk1 - thr1
    warn_txns = []
    if need_out > 0:
        wo = http("POST", "/stock/out", token=admin, body={
            "consumableId": 1, "quantity": need_out, "receiverId": 4, "purpose": f"{MARK} WARN eq", "remark": f"{MARK}",
        })
        wt = ((data_of(wo) or {}).get("transaction") or {}).get("id")
        if wt:
            warn_txns.append(wt)
            stock_txn_ids_to_reverse.append(wt)
        stk1 = float((data_of(wo) or {}).get("stockQty") or stk1)
    wids = warnings_ids(admin)
    record("WARN-02", "库存等于阈值时预警", "CM-0001 出现在预警列表",
           1 in wids and stk1 == thr1,
           f"stock={stk1} thr={thr1} in_warnings={1 in wids} warnings={wids}")

    # WARN-01 below threshold
    if stk1 > 0:
        wo2 = http("POST", "/stock/out", token=admin, body={
            "consumableId": 1, "quantity": min(1, stk1), "receiverId": 4, "purpose": f"{MARK} WARN below", "remark": f"{MARK}",
        })
        wt2 = ((data_of(wo2) or {}).get("transaction") or {}).get("id")
        if wt2:
            stock_txn_ids_to_reverse.append(wt2)
        stk1b = float((data_of(wo2) or {}).get("stockQty") or 0)
        wids2 = warnings_ids(admin)
        record("WARN-01", "库存低于阈值预警", "仍在预警列表",
               1 in wids2 and stk1b < thr1,
               f"stock={stk1b} thr={thr1} in_warnings={1 in wids2}")
    else:
        record("WARN-01", "库存低于阈值预警", "仍在预警列表", 1 in warnings_ids(admin), "stock already 0")

    # WARN-03 CM-0004 should be above threshold if restored — check CM-0003 after we may have emptied; use CM-0004 after concurrent maybe 0
    # Force CM-0004 above: in enough then check not in warnings, then reverse that in later
    c4 = get_consumable(admin, 4)
    thr4 = float(c4.get("warningThreshold") or 0)
    stk4 = float(c4.get("stockQty") or 0)
    add = max(0, thr4 + 2 - stk4)
    if add > 0:
        wi = http("POST", "/stock/in", token=admin, body={"consumableId": 4, "quantity": add, "remark": f"{MARK} WARN-03 lift"})
        wti = ((data_of(wi) or {}).get("transaction") or {}).get("id")
        if wti:
            stock_txn_ids_to_reverse.append(wti)
    wids3 = warnings_ids(admin)
    c4n = get_consumable(admin, 4)
    record("WARN-03", "库存高于阈值不预警", "CM-0004 不在预警列表",
           4 not in wids3 and float(c4n.get("stockQty") or 0) > float(c4n.get("warningThreshold") or 0),
           f"stock={c4n.get('stockQty')} thr={c4n.get('warningThreshold')} warnings={wids3}")

    # WARN-04: in to lift CM-0001 above threshold
    c1n = get_consumable(admin, 1)
    need_in = float(c1n.get("warningThreshold") or 0) - float(c1n.get("stockQty") or 0) + 1
    if need_in > 0:
        wi1 = http("POST", "/stock/in", token=admin, body={"consumableId": 1, "quantity": need_in, "remark": f"{MARK} WARN-04 lift"})
        wti1 = ((data_of(wi1) or {}).get("transaction") or {}).get("id")
        if wti1:
            stock_txn_ids_to_reverse.append(wti1)
    wids4 = warnings_ids(admin)
    c1m = get_consumable(admin, 1)
    record("WARN-04", "入库回升后预警解除", "CM-0001 不在预警列表",
           1 not in wids4 and float(c1m.get("stockQty") or 0) > float(c1m.get("warningThreshold") or 0),
           f"stock={c1m.get('stockQty')} thr={c1m.get('warningThreshold')} warnings={wids4}")

    w_s = http("GET", "/stock/warnings", token=s1)
    w_t = http("GET", "/stock/warnings", token=teacher)
    w_a = http("GET", "/stock/warnings", token=admin)
    record("WARN-05", "仅管理员可看预警", "学生教师403；管理员200",
           w_s.get("status") == 403 and w_t.get("status") == 403 and w_a.get("status") == 200,
           f"s={w_s.get('status')} t={w_t.get('status')} a={w_a.get('status')}")

    # WARN-06: CM-0002 still warning independently
    wids6 = warnings_ids(admin)
    c2 = get_consumable(admin, 2)
    record("WARN-06", "多耗材阈值独立", "CM-0002 仍按自身阈值预警",
           (2 in wids6) == (float(c2.get("stockQty") or 0) <= float(c2.get("warningThreshold") or 0)),
           f"CM-0002 stock={c2.get('stockQty')} thr={c2.get('warningThreshold')} in_warnings={2 in wids6} all={wids6}")

    # ---------- STAT ----------
    st1 = http("GET", "/statistics/equipment-utilization?startDate=2026-12-01&endDate=2026-12-31", token=admin)
    st1t = http("GET", "/statistics/equipment-utilization?startDate=2026-12-01&endDate=2026-12-31", token=teacher)
    record("STAT-01", "设备利用率统计可访问", "管理员与教师 200",
           st1.get("status") == 200 and st1t.get("status") == 200,
           f"admin={st1.get('status')} teacher={st1t.get('status')}")

    st2 = http("GET", "/statistics/consumable-consumption?startDate=2026-12-01&endDate=2026-12-31", token=admin)
    record("STAT-02", "耗材消耗统计可访问", "200",
           st2.get("status") == 200,
           f"status={st2.get('status')} keys={list((data_of(st2) or {}).keys()) if isinstance(data_of(st2), dict) else type(data_of(st2))}")

    st3 = http("GET", "/statistics/equipment-utilization?startDate=2026-12-01&endDate=2026-12-31", token=s1)
    record("STAT-03", "学生不能看统计", "403",
           st3.get("status") == 403,
           f"status={st3.get('status')}")

    # ---------- CLEANUP ----------
    cleanup_section(admin, s1, s2, teacher, eq_id, eq_code)

    # protect still intact
    prot2 = http("GET", "/reservations?page=1&size=100&equipmentId=5", token=admin)
    still = any(x.get("reservationNo") == PROTECTED_NO and x.get("status") == "COMPLETED" for x in ((data_of(prot2) or {}).get("list") or []))
    record("POST-01", "保护预约未被改动", f"{PROTECTED_NO} 仍为 COMPLETED", still, f"intact={still}")

    write_reports(t0)


def cleanup_section(admin: str, s1: str, s2: str, teacher: str, eq_id: Optional[int], eq_code: str):
    cleanup_notes.append("Start cleanup via API only")
    # Cancel/reject all tracked PENDING/APPROVED test reservations
    # Refresh statuses
    seen = set()
    for item in list(created_reservations):
        rid = item.get("id")
        if not rid or rid in seen:
            continue
        seen.add(rid)
        dtl = http("GET", f"/reservations/{rid}", token=admin)
        if dtl.get("status") == 404:
            continue
        d = data_of(dtl) or {}
        no = d.get("reservationNo")
        if no == PROTECTED_NO:
            cleanup_notes.append(f"SKIP protected {no}")
            continue
        purpose = d.get("purpose") or ""
        st = d.get("status")
        if st in ("PENDING", "APPROVED"):
            # only cancel test ones or all we created
            r = cancel_res(admin, None, rid, True)
            cleanup_notes.append(f"cancel {no} was {st} -> {r.get('status')} {(data_of(r) or {}).get('status')}")
        elif st in ("REJECTED", "CANCELLED", "COMPLETED", "NO_SHOW", "IN_USE"):
            cleanup_notes.append(f"leave {no} status={st} purpose={purpose}")

    # Also search recent reservations with [TC-TEST] in purpose via admin list
    lst = http("GET", "/reservations?page=1&size=100", token=admin)
    for x in (data_of(lst) or {}).get("list") or []:
        if MARK in (x.get("purpose") or "") and x.get("status") in ("PENDING", "APPROVED"):
            if x.get("reservationNo") == PROTECTED_NO:
                continue
            r = cancel_res(admin, None, x["id"], True)
            cleanup_notes.append(f"sweep cancel {x.get('reservationNo')} -> {r.get('status')}")

    # Reverse stock txns in reverse order (OUT before IN when dependent)
    # Prefer: reverse OUT types first, then IN
    # Fetch txn types
    typed = []
    for tid in stock_txn_ids_to_reverse:
        # list filter by searching transactions pages — get detail via list
        typed.append(tid)
    # reverse unique preserving order reversed
    uniq = []
    for tid in typed:
        if tid not in uniq:
            uniq.append(tid)
    # Get all recent txns with MARK
    txpage = http("GET", "/stock/transactions?page=1&size=100", token=admin)
    mark_txns = []
    for t in (data_of(txpage) or {}).get("list") or []:
        if MARK in (t.get("remark") or "") or MARK in (t.get("purpose") or ""):
            mark_txns.append(t)
        elif t.get("id") in uniq:
            mark_txns.append(t)
    # Order: OUT/IN first (originals), skip already reversed
    originals = [t for t in mark_txns if t.get("txnType") in ("IN", "OUT") and not t.get("reversed")]
    # Also check field names
    if not originals:
        originals = [t for t in mark_txns if t.get("txnType") in ("IN", "OUT")]
    # Reverse OUTs first then INs
    outs_first = [t for t in originals if t.get("txnType") == "OUT"] + [t for t in originals if t.get("txnType") == "IN"]
    reversed_ids = set()
    for t in outs_first:
        tid = t.get("id")
        if tid in reversed_ids:
            continue
        # skip if already has reverse
        rr = http("POST", f"/stock/transactions/{tid}/reverse", token=admin, body={"reason": f"{MARK} cleanup reverse"})
        cleanup_notes.append(f"reverse txn {tid} type={t.get('txnType')} -> {rr.get('status')} {msg_of(rr)}")
        if rr.get("status") in (200, 201):
            reversed_ids.add(tid)

    # Also reverse by tracked ids not caught
    for tid in reversed(uniq):
        if tid in reversed_ids:
            continue
        rr = http("POST", f"/stock/transactions/{tid}/reverse", token=admin, body={"reason": f"{MARK} cleanup reverse tracked"})
        cleanup_notes.append(f"reverse tracked {tid} -> {rr.get('status')} {msg_of(rr)}")

    # Delete test equipment if possible
    if eq_id:
        # ensure disabled
        http("PUT", f"/equipment/{eq_id}/status", token=admin, body={"status": "DISABLED"})
        dele = http("DELETE", f"/equipment/{eq_id}", token=admin)
        cleanup_notes.append(f"delete equipment {eq_id} {eq_code} -> {dele.get('status')} {msg_of(dele)}")
        if dele.get("status") != 200:
            cleanup_notes.append("equipment left DISABLED (has history or delete forbidden)")

    # Stock verification vs baseline
    for cid, base in baseline_stocks.items():
        cur = float(get_consumable(admin, cid).get("stockQty") or 0)
        cleanup_notes.append(f"stock CM id={cid}: baseline={base} current={cur} delta={cur-base}")


def write_reports(t0: datetime):
    t1 = now_local()
    passed = [r for r in results if r["passed"]]
    failed = [r for r in results if not r["passed"]]

    # 执行记录
    lines = []
    lines.append("# 执行记录")
    lines.append("")
    lines.append(f"- 开始：{fmt(t0)}（Asia/Shanghai）")
    lines.append(f"- 结束：{fmt(t1)}（Asia/Shanghai）")
    lines.append(f"- 后端：{BASE}")
    lines.append(f"- 通过：{len(passed)} / 总计：{len(results)}")
    lines.append(f"- 失败：{len(failed)}")
    lines.append("")
    lines.append("| 编号 | 结果 | 标题 | 实际结果摘要 |")
    lines.append("| --- | --- | --- | --- |")
    for r in results:
        flag = "通过" if r["passed"] else "**失败**"
        actual = (r["actual"] or "").replace("|", "\\|").replace("\n", " ")
        lines.append(f"| {r['id']} | {flag} | {r['title']} | {actual[:200]} |")
    lines.append("")
    lines.append("## 详细证据")
    for r in results:
        lines.append(f"### {r['id']} {r['title']}")
        lines.append(f"- 预期：{r['expected']}")
        lines.append(f"- 结果：{'通过' if r['passed'] else '失败'}")
        lines.append(f"- 实际：{r['actual']}")
        if r.get("evidence"):
            lines.append(f"- 证据：{r['evidence']}")
        lines.append(f"- 时间：{r['at']}（Asia/Shanghai）")
        lines.append("")
    (OUT_DIR / "执行记录.md").write_text("\n".join(lines), encoding="utf-8")

    # 缺陷记录
    dlines = ["# 缺陷记录", ""]
    if not failed:
        dlines.append("本次执行无失败用例，无缺陷。")
    else:
        dlines.append("| 缺陷ID | 关联用例 | 现象 | 复现要点 |")
        dlines.append("| --- | --- | --- | --- |")
        for i, r in enumerate(failed, 1):
            dlines.append(f"| DEF-{i:02d} | {r['id']} | {r['actual'][:180]} | 按正式用例 {r['id']} 步骤；环境 {BASE} |")
            dlines.append("")
            dlines.append(f"### DEF-{i:02d} ({r['id']})")
            dlines.append(f"- 标题：{r['title']}")
            dlines.append(f"- 预期：{r['expected']}")
            dlines.append(f"- 实际：{r['actual']}")
            dlines.append(f"- 证据：{r.get('evidence')}")
            dlines.append("")
    (OUT_DIR / "缺陷记录.md").write_text("\n".join(dlines), encoding="utf-8")

    # 清理核对
    cl = ["# 测试数据清理核对", ""]
    cl.append(f"- 核对时间：{fmt(t1)}（Asia/Shanghai）")
    cl.append(f"- 保护预约 {PROTECTED_NO}：见 POST-01 结果")
    cl.append("- 清理手段：取消/驳回接口；出入库冲销接口；测试设备删除或停用")
    cl.append("- **未**直接改库，**未**写入数据库密码，**未**修改演示账号")
    cl.append("")
    cl.append("## 清理日志")
    for n in cleanup_notes:
        cl.append(f"- {n}")
    cl.append("")
    cl.append("## 无法清理的测试残留")
    if completed_leftovers:
        for n in completed_leftovers:
            cl.append(f"- COMPLETED 预约 {n}（业务规则不可取消，继续占用其历史时段）")
    else:
        cl.append("- 无 COMPLETED 残留（或 USE-01 未成功）")
    cl.append("")
    cl.append("## 库存对照")
    # re-login admin for final stock? baseline already in cleanup_notes
    cl.append("见清理日志中的 stock CM id 行；目标为与测试前 baseline 一致（演示 CM-0002 预警状态应保持）。")
    cl.append("")
    (OUT_DIR / "测试数据清理核对.md").write_text("\n".join(cl), encoding="utf-8")

    # summary json
    summary = {
        "passed": [r["id"] for r in passed],
        "failed": [{"id": r["id"], "reason": r["actual"]} for r in failed],
        "passed_count": len(passed),
        "failed_count": len(failed),
        "completed_leftovers": completed_leftovers,
        "cleanup_notes_tail": cleanup_notes[-30:],
    }
    (OUT_DIR / "execution_summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print("=== DONE passed", len(passed), "failed", len(failed))
    for r in failed:
        print("FAIL", r["id"], r["actual"][:200])


if __name__ == "__main__":
    try:
        run()
    except Exception:
        traceback.print_exc()
        write_reports(now_local())
