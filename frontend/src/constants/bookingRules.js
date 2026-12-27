// 预约时间规则，依据 requirements/01-需求分析说明书.md 第 7.1 节（设计假设 A14）。
// 需求建议这些参数做成配置或常量，便于调整。前端校验只用于即时提示，最终以后端校验为准。
export const BOOKING_RULES = Object.freeze({
  slotMinutes: 30,        // 开始、结束时刻为整点或半点
  openStart: '08:00',     // 每天开放开始
  openEnd: '22:00',       // 每天开放结束
  minDurationMinutes: 30, // 单次最短
  maxDurationMinutes: 240,// 单次最长 4 小时
  maxAdvanceDays: 14,     // 最多提前 14 天（含第 14 天）
})

// 使用登记时间窗口，依据 01 第 7.5 节（设计假设 A9）
export const USAGE_RULES = Object.freeze({
  startWindowBeforeMinutes: 15,
  startWindowAfterMinutes: 30,
})
