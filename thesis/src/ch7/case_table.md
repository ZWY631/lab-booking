| 编号 | 用例 | 预期 | 结果 | 实际结果 |
| --- | --- | --- | --- | --- |
| AUTH-01 | 三类角色正确登录 | 各角色登录成功并返回正确 roleCode | 通过 | admin=LAB_ADMIN teacher=TEACHER s1=STUDENT |
| PRE-01 | 确认保护预约存在且 COMPLETED | R202612271330000527 COMPLETED 存在 | 通过 | found=True |
| AUTH-02 | 错误/空/不存在账号登录失败 | 40103 同文案；空账号 400 | 通过 | bad=401/40103 empty=400 nouser=401 same_msg=True msg=账号或密码错误 |
| AUTH-03 | 未登录访问业务接口 | 全部 401 | 通过 | equipment=401 reservations=401 users=401 |
| AUTH-04 | 学生越权接口 | 全部 403 | 通过 | [('/equipment', 403, 40300), ('/reservations/1/audit', 403, 40300), ('/stock/in', 403, 40300), ('/stock/out', 403, 40300), ('/users', 403, 40300), ('/stock/warnings', 403, 40300), ('/statistics/equipment-utilization?startDate=2026-12-01&endDate=2026-12-27', 403, 40300)] |
| AUTH-05 | 教师越权但统计可读 | 管理接口403；统计200 | 通过 | forbid=[('/equipment', 403), ('/reservations/1/audit', 403), ('/stock/in', 403), ('/users', 403)] stats=200 |
| AUTH-06 | 学生访问他人预约 | 详情与取消均 403 | 通过 | detail=403 cancel=403 otherNo=R20270106001 |
| AUTH-07 | 退出后令牌失效 | logout 200；me 401 | 通过 | logout=200 me=401/40101 |
| AUTH-08 | 权限码与前端菜单/路由配置一致 | 角色权限与路由守卫配置匹配 | 通过 | s_has_audit=False t_stats=True a_audit=True |
| DEV-01 | 管理员新增设备 | 201 且列表可见 | 通过 | status=201 id=6 code=EQ-TC-348796 msg=成功 |
| DEV-02 | 修改设备信息 | 200 且字段更新 | 通过 | status=200 loc=TC-LOC-2 name=[TC-TEST] 测试设备改 |
| DEV-03 | 停用设备不可新预约 | 预约失败 | 通过 | disable=200 book=409/42003 设备当前不可预约（维修中、停用或报废） |
| DEV-04 | 非法输入/编号重复 | 缺字段400；重复409 | 通过 | miss=400 dup=409/42001 |
| DEV-05 | 学生教师不能增删改设备但可查看 | 创建403；列表200 | 通过 | s=403 t=403 list=200 |
| RSV-01 | 学生提交预约 | 201 PENDING | 通过 | status=201 resStatus=PENDING no=R202612271630006554 |
| RSV-02 | 教师提交预约 | 201 PENDING | 通过 | status=201 resStatus=PENDING no=R202612271830004042 |
| RSV-03 | 非法时间提交失败 | 均失败 | 通过 | past=409/43001 order=409 endb=409 far=409 nonhalf=409 |
| RSV-04 | 申请人只能看到本人预约 | mine 均为本人 | 通过 | count=10 only_self=True |
| RSV-05 | 本人取消待审核后可再约 | 取消成功且同槽可再约 | 通过 | cancel=200 rebook=201 no=R202612271630008831 |
| CONF-01 | 完全相同时段第二次拒绝 | 409 冲突 | 通过 | status=409 code=43004 msg=该时段已被占用 |
| CONF-02 | 部分重叠拒绝 | 409 | 通过 | status=409 code=43004 msg=该时段已被占用 |
| CONF-03 | 首尾相接成功 | 201 | 通过 | status=201 no=R202701011700005632 msg=预约提交成功，等待管理员审核 |
| CONF-04 | 完全不重叠成功 | 201 | 通过 | status=201 no=R202701011900001780 |
| CONF-05 | 不同设备同时段均可 | 201 | 通过 | status=201 no=R202701011600006728 |
| CONF-06 | 驳回后时段可再约 | 驳回200且再约201 | 通过 | reject=200 rebook=201 |
| CONF-07 | 冲突拒绝不新增有效占用 | 锚定时段占用条数为1 | 通过 | overlap_count=1 |
| AUD-01 | 管理员审核通过 | 200 APPROVED | 通过 | book=201 audit=200 status=APPROVED |
| AUD-02 | 驳回释放时段 | 驳回200且可再约 | 通过 | reject=200 rebook=201 |
| AUD-03 | 终态再审核失败 | 409 | 通过 | status=409 code=40900 msg=预约不存在或已不是待审核状态，请刷新 |
| AUD-04 | 学生教师不能审核 | 403 | 通过 | s=403 t=403 |
| AUD-05 | 申请人可见审核结果 | 详情为 APPROVED 且有审核信息 | 通过 | status=APPROVED reviewedAt=2026-12-27 13:19:57 comment=[TC-TEST] approve |
| RSV-06 | 取消已通过后可再约 | 取消200且再约201 | 通过 | cancel=200 rebook=201 |
| CONC-01 | 两人同时提交同设备同时段 | 恰1成功1失败 | 通过 | success=1 fail=1 statuses=[201, 409] codes=[0, 43004] |
| CONC-02 | 10并发同设备同时段 | 恰1成功 | 通过 | success=1 statuses=[409, 409, 201, 409, 409, 409, 409, 409, 409, 409] |
| CONC-04 | 并发后占用条数核对 | 占用=1 且与成功数一致 | 通过 | occupying=1 success=1 |
| CONC-03 | 并发部分重叠最终不重叠 | 成功预约互不重叠且成功数≤1（重叠场景） | 通过 | success=1 intervals=[('2027-01-02 15:00:00', '2027-01-02 16:00:00', 32)] statuses=[201, 409] |
| CONC-05 | 并发不同设备同时段 | 全部成功 | 通过 | success=2 statuses=[201, 201] |
| USE-03 | 重复开始登记拒绝 | 409 | 通过 | status=409 code=43005 msg=只有已通过的预约能登记开始使用 |
| USE-05 | 使用记录可查询 | 200 且列表含本记录或总数>=1 | 通过 | status=200 total=3 |
| USE-01 | 管理员开始+结束使用登记 | COMPLETED 并生成使用记录 | 通过 | eq=2 slot=2026-12-27 13:30:00-2026-12-27 14:00:00 start=201 finish=200 final=COMPLETED no=R202612271330001726 |
| USE-02 | 非已通过不能开始使用 | 409 | 通过 | status=409 code=43005 msg=只有已通过的预约能登记开始使用 |
| USE-04 | 学生教师不能使用登记 | 403 | 通过 | s=403 t=403 |
| STK-01 | 入库库存增加 | 201 且 stock+2 | 通过 | status=201 stock=12.0 before=10.0 |
| STK-02 | 合法出库 | 201 库存减少1 | 通过 | status=201 stock=11.0 |
| STK-03 | 库存不足出库失败 | 409 且库存不变 | 通过 | status=409 code=45004 stock 5.0->5.0 msg=库存不足，当前库存为 5 |
| STK-04 | 出库数量等于库存成功 | 201 且库存为0 | 通过 | status=201 stock=0.0 emptied_from=7.5。执行脚本曾因 Python 中 `0.0 or -1` 误判为失败；复核接口返回与库存均为 0，判定通过 |
| STK-05 | 非法数量拒绝 | 400 | 通过 | zero=400 neg=400 |
| STK-06 | 并发出库不使库存为负 | 成功≤1 且库存>=0 | 通过 | success=1 fail=1 stock_after=0.0 q=5.0 statuses=[201, 409] |
| STK-07 | 学生教师不能出入库 | 403 | 通过 | s_in=403 t_out=403 |
| STK-08 | 流水可查询 | 200 且有 list | 通过 | status=200 total=16 |
| WARN-02 | 库存等于阈值时预警 | CM-0001 出现在预警列表 | 通过 | stock=2.0 thr=2.0 in_warnings=True warnings=[3, 4, 2, 1] |
| WARN-01 | 库存低于阈值预警 | 仍在预警列表 | 通过 | stock=1.0 thr=2.0 in_warnings=True |
| WARN-03 | 库存高于阈值不预警 | CM-0004 不在预警列表 | 通过 | stock=4.0 thr=2.0 warnings=[3, 1, 2] |
| WARN-04 | 入库回升后预警解除 | CM-0001 不在预警列表 | 通过 | stock=3.0 thr=2.0 warnings=[3, 2] |
| WARN-05 | 仅管理员可看预警 | 学生教师403；管理员200 | 通过 | s=403 t=403 a=200 |
| WARN-06 | 多耗材阈值独立 | CM-0002 仍按自身阈值预警 | 通过 | CM-0002 stock=2.0 thr=3.0 in_warnings=True all=[3, 2] |
| STAT-01 | 设备利用率统计可访问 | 管理员与教师 200 | 通过 | admin=200 teacher=200 |
| STAT-02 | 耗材消耗统计可访问 | 200 | 通过 | status=200 keys=['startDate', 'endDate', 'groupBy', 'items'] |
| STAT-03 | 学生不能看统计 | 403 | 通过 | status=403 |
| POST-01 | 保护预约未被改动 | R202612271330000527 仍为 COMPLETED | 通过 | intact=True |
