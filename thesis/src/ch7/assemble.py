from pathlib import Path
root = Path("/workspace/lab-booking/thesis")
base = (root / "毕业论文-前六章.md").read_text(encoding="utf-8")
chapters = (root / "src/ch7/chapters.md").read_text(encoding="utf-8")

base = base.replace('subtitle: "毕业论文（前六章稿）"', 'subtitle: "毕业论文（全文稿）"')
old_note = "稿件说明：本稿为毕业论文前六章，包括第1章绪论、第2章相关技术、第3章系统需求分析、第4章系统总体设计、第5章数据库设计。第5章已依据定稿的数据库设计撰写。第6章系统详细设计与实现已依据实际代码撰写。第7章系统测试待正式测试记录形成后再撰写。下文摘要为待补全的草稿。"
new_note = "稿件说明：本稿为毕业论文全文，包括摘要、第1章至第8章和参考文献。第7章依据正式测试记录撰写，第8章为总结与展望。"
assert old_note in base, "note missing"
base = base.replace(old_note, new_note)

old_abs_title = "# 摘要（草稿，待补全）"
assert old_abs_title in base
base = base.replace(old_abs_title, "# 摘要")
old_abs = """高校实验室设备预约在不少场景下仍依赖人工登记，容易出现时段冲突，耗材库存也不够清楚。针对这些问题，本课题拟设计并实现一个基于Spring Boot与Vue的实验室设备预约与耗材管理系统。系统采用B/S架构和前后端分离方式，后端使用Spring Boot 3，前端使用Vue 3，数据库使用MySQL 8，面向学生、教师和实验室管理员三类角色，拟提供设备信息维护、预约申请、时段冲突检测、预约审核、使用登记、耗材入库与出库、库存预警以及设备利用率与耗材消耗统计等功能。

本课题的专业方向为软件工程（数据库方向），重点放在预约业务的数据建模、事务控制和权限管理上，目标是保证同一设备在相同时段不被重复预约，并使耗材库存的变更可追溯、不为负。本文前四章完成了绪论、相关技术介绍、需求分析和总体设计。需求分析明确了三类角色的职责边界、功能需求与非功能需求、预约状态及其流转、用例和业务流程；总体设计给出了系统架构、功能模块划分、关键业务流程的设计要点和权限模型。

数据库设计确定了用户、设备、预约、使用记录、耗材、出入库流水等数据表，通过生成列、约束、触发器与应用层事务约定落实预约冲突约束和库存变更规则；建库脚本的实际验证环境为MariaDB 11.8.9。

【待补全：系统实现情况、测试结果与结论，待相应工作完成后填写。】"""
new_abs = """高校实验室设备预约在不少场景下仍依赖人工登记，容易出现时段冲突，耗材库存也不够清楚。针对这些问题，本课题设计并实现了一个基于Spring Boot与Vue的实验室设备预约与耗材管理系统。系统采用B/S架构和前后端分离方式，后端使用Spring Boot 3，前端使用Vue 3，面向学生、教师和实验室管理员三类角色，提供设备信息维护、预约申请、时段冲突检测、预约审核、使用登记、耗材入库与出库、库存预警以及设备利用率与耗材消耗统计等功能。选题中的目标数据库是MySQL 8.0；本次实际运行和验证环境是Debian Linux和MariaDB 11.8.9，没有在MySQL 8.0上实测。

本课题的专业方向为软件工程（数据库方向），重点放在预约业务的数据建模、事务控制和权限管理上，目标是保证同一设备在相同时段不被重复预约，并使耗材库存的变更可追溯、不为负。需求分析明确了三类角色的职责边界、功能需求与非功能需求、预约状态及其流转、用例和业务流程；总体设计给出了系统架构、功能模块划分、关键业务流程的设计要点和权限模型。

数据库设计确定了用户、设备、预约、使用记录、耗材、出入库流水等14张表，通过生成列、约束、触发器与应用层事务约定落实预约冲突约束和库存变更规则。当天尚未开始的时段可以预约，开始时刻必须晚于提交时的当前时刻，最晚可预约未来14天内（含第14天）的时段。并发预约方面，触发器作为兜底，后端提交预约时必须在同一事务中先锁定设备行，再用FOR UPDATE检查重叠。

系统实现与上述设计一致。后端在同一事务中按先锁定设备行、再用FOR UPDATE检查重叠的顺序提交预约，并实现了审核、使用登记、出入库、预警、统计和权限控制。前端按角色提供对应页面。正式测试共60项，通过60项，失败0项。其中STK-04起初被测试脚本误判为失败，原因是断言在库存为0.0时把0.0当成假值；接口实际返回HTTP 201、库存0.0，后来已更正为通过。"""
assert old_abs in base, "abstract missing"
base = base.replace(old_abs, new_abs)

base = base.replace("# Abstract (Draft, to be completed)", "# Abstract")
old_en = """In many university laboratories, equipment reservation still relies on manual registration, which easily leads to time-slot conflicts, and the stock of consumables is often unclear. To address these problems, this project plans to design and implement a laboratory equipment reservation and consumable management system based on Spring Boot and Vue. The system adopts a B/S architecture with a separated front end and back end: Spring Boot 3 for the back end, Vue 3 for the front end, and MySQL 8 for the database. It serves three roles, namely students, teachers and laboratory administrators, and is planned to provide equipment information maintenance, reservation application, time-slot conflict detection, reservation approval, usage registration, consumable stock-in and stock-out, inventory warning, and statistics on equipment utilization and consumable consumption.

As the major direction is software engineering (database orientation), the project focuses on data modeling, transaction control and permission management for reservation business, aiming to ensure that the same equipment is not reserved repeatedly in the same time slot and that changes in consumable stock are traceable and never negative. The first four chapters of this thesis present the introduction, related technologies, requirement analysis and overall design.

The database design defines tables for users, equipment, reservations, usage records, consumables and stock transactions, and enforces reservation conflict constraints and stock change rules through generated columns, constraints, triggers and an application-level transaction convention. The database scripts were verified on MariaDB 11.8.9.

[To be completed: system implementation, test results and conclusions.]"""
new_en = """In many university laboratories, equipment reservation still relies on manual registration, which easily leads to time-slot conflicts, and the stock of consumables is often unclear. To address these problems, this project designs and implements a laboratory equipment reservation and consumable management system based on Spring Boot and Vue. The system adopts a B/S architecture with a separated front end and back end: Spring Boot 3 for the back end and Vue 3 for the front end. It serves three roles, namely students, teachers and laboratory administrators, and provides equipment information maintenance, reservation application, time-slot conflict detection, reservation approval, usage registration, consumable stock-in and stock-out, inventory warning, and statistics on equipment utilization and consumable consumption. The target database in the topic proposal is MySQL 8.0. The actual runtime and verification environment is Debian Linux with MariaDB 11.8.9, and the system was not tested on MySQL 8.0.

As the major direction is software engineering (database orientation), the project focuses on data modeling, transaction control and permission management for reservation business, aiming to ensure that the same equipment is not reserved repeatedly in the same time slot and that changes in consumable stock are traceable and never negative. The requirement analysis defines the responsibilities of the three roles, the functional and non-functional requirements, reservation states and transitions, use cases and business processes. The overall design presents the system architecture, functional modules, key business processes and the permission model.

The database design defines 14 tables for users, equipment, reservations, usage records, consumables and stock transactions, and enforces reservation conflict constraints and stock change rules through generated columns, constraints, triggers and an application-level transaction convention. A later slot on the same day can be reserved, provided that the start time is later than the current time when the reservation is submitted. The latest reservable slot is within the next 14 days, including the 14th day. For concurrent reservations, triggers act as a fallback. When submitting a reservation, the back end must lock the equipment row first and then check overlaps with FOR UPDATE in the same transaction.

The implementation follows this design. The back end submits reservations in one transaction by locking the equipment row and then checking overlaps with FOR UPDATE, and it also implements approval, usage registration, stock operations, inventory warnings, statistics and permission control. The front end provides pages according to roles. The formal test record contains 60 cases, of which 60 passed and 0 failed. STK-04 was initially marked as failed by the test script because the assertion treated stock quantity 0.0 as a false value. The interface actually returned HTTP 201 and stock 0.0, and the case was later corrected to passed."""
assert old_en in base, "english abstract missing"
base = base.replace(old_en, new_en)

old_org7 = "第7章 系统测试。待测试完成后，按实际的测试用例和测试记录撰写。"
new_org7 = "第7章 系统测试。依据正式测试用例和执行记录，说明测试环境与方法、功能测试、并发重复预约测试、库存边界测试、越权测试和测试结果。"
assert old_org7 in base
base = base.replace(old_org7, new_org7)
old_org8 = "第8章 总结与展望。总结全文工作，说明不足与后续改进方向。"
assert old_org8 in base

old_ch6 = "本章没有写入系统测试结论，第7章待正式测试记录形成后再撰写。"
new_ch6 = "系统测试结果见第7章。"
assert old_ch6 in base
base = base.replace(old_ch6, new_ch6)

marker = "# 参考文献"
assert base.count(marker) == 1
base = base.replace(marker, chapters.strip() + "\n\n" + marker)
(root / "毕业论文-全文.md").write_text(base, encoding="utf-8")
print("assembled")
