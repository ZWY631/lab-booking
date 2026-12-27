
import re
src = open("/workspace/lab-booking/thesis/毕业论文-前四章.md", encoding="utf-8").read()
ch5 = open("/workspace/lab-booking/thesis/src/chapter5.md", encoding="utf-8").read().strip() + "\n"

changes = []
def rep(s, old, new, label):
    n = s.count(old)
    if n == 0:
        raise SystemExit("missing: " + label)
    changes.append((label, n))
    return s.replace(old, new)

s = src
s = rep(s,
    "| 提前天数 | 最早可预约当天之后的时段，最晚可预约未来14天内（含第14天）的时段 |",
    "| 可预约范围 | 当天稍晚的时段可以预约。开始时刻必须晚于提交时的当前时刻，并且最晚可预约未来14天内（含第14天）的时段 |",
    "表3-5 提前天数行")

note4 = "> 稿件说明：本稿为毕业论文前四章，包括第1章绪论、第2章相关技术、第3章系统需求分析、第4章系统总体设计。第5章数据库设计待 database/ 定稿后撰写；第6章系统详细设计与实现、第7章系统测试待系统实现和测试完成后撰写。下文摘要为待补全的草稿。"
note4_new = "> 稿件说明：本稿为毕业论文前四章，包括第1章绪论、第2章相关技术、第3章系统需求分析、第4章系统总体设计，其中预约时间规则已按确认意见修订。第5章数据库设计已撰写，见《毕业论文-前五章》。第6章系统详细设计与实现、第7章系统测试待系统实现和测试完成后撰写。下文摘要为待补全的草稿。"
note5 = "> 稿件说明：本稿为毕业论文前五章，包括第1章绪论、第2章相关技术、第3章系统需求分析、第4章系统总体设计、第5章数据库设计。第5章已依据定稿的数据库设计撰写。第6章系统详细设计与实现、第7章系统测试待系统实现和测试完成后撰写。下文摘要为待补全的草稿。"
s = rep(s, note4, note4_new, "稿件说明")

s = rep(s,
    "【待补全：系统实现情况、数据库设计要点、测试结果与结论，待相应工作完成后填写。】",
    "数据库设计确定了用户、设备、预约、使用记录、耗材、出入库流水等数据表，通过生成列、约束、触发器与应用层事务约定落实预约冲突约束和库存变更规则；建库脚本的实际验证环境为MariaDB 11.8.9。\n\n【待补全：系统实现情况、测试结果与结论，待相应工作完成后填写。】",
    "摘要待补全")
s = rep(s,
    "[To be completed: system implementation, key points of database design, test results and conclusions.]",
    "The database design defines tables for users, equipment, reservations, usage records, consumables and stock transactions, and enforces reservation conflict constraints and stock change rules through generated columns, constraints, triggers and an application-level transaction convention. The database scripts were verified on MariaDB 11.8.9.\n\n[To be completed: system implementation, test results and conclusions.]",
    "Abstract待补全")

s = rep(s,
    "具体的表结构、字段和约束实现在数据库设计阶段确定，本文第5章将在数据库设计定稿后撰写。",
    "具体的概念结构、逻辑结构、预约冲突约束、库存变更规则以及事务控制与并发处理见第5章。",
    "1.3 数据设计")
s = rep(s,
    "第5章 数据库设计。待数据库设计定稿后，按实际的表结构、约束和脚本撰写。",
    "第5章 数据库设计。给出概念结构设计、逻辑结构设计、预约冲突约束、库存变更规则，以及事务控制与并发下的重复预约防止。",
    "1.4 第5章说明")
s = rep(s,
    "subtitle: \"毕业论文（前四章稿）\"",
    "subtitle: \"毕业论文（前四章稿）\"",
    "subtitle保持")

s = rep(s,
    "数据库的表结构、字段和约束实现尚在按需求对齐，本章只按需求文档已经写明的数据需求作概述，不展开具体表结构。",
    "本章只按需求文档已经写明的数据需求作概述，不展开具体表结构；数据库的概念结构、逻辑结构、约束和规则见第5章。",
    "第4章引言")
s = rep(s,
    "数据库的概念结构、逻辑结构、预约冲突约束和库存变更规则的具体设计，将在数据库设计定稿后于第5章中撰写。",
    "数据库的概念结构、逻辑结构、预约冲突约束、库存变更规则以及事务控制与并发处理见第5章。",
    "4.6 本章小结")

open("/workspace/lab-booking/thesis/毕业论文-前四章.md", "w", encoding="utf-8").write(s)

five = s.replace(note4_new, note5).replace("subtitle: \"毕业论文（前四章稿）\"", "subtitle: \"毕业论文（前五章稿）\"")
marker = "\n# 参考文献"
assert five.count(marker) == 1
five = five.replace(marker, "\n" + ch5 + marker)
open("/workspace/lab-booking/thesis/毕业论文-前五章.md", "w", encoding="utf-8").write(five)
for c in changes:
    print(c)
print("done")
