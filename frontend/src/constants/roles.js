// 角色编码取自 database/表结构说明.md 中 sys_role.role_code 的取值（STUDENT / TEACHER / LAB_ADMIN）。
// 仅作为前端内部标识；登录接口实际返回的角色字段名与取值，待接口说明确定后在 src/api/auth.js 中映射到这里。
export const ROLES = Object.freeze({
  STUDENT: 'STUDENT',
  TEACHER: 'TEACHER',
  LAB_ADMIN: 'LAB_ADMIN',
})

export const ROLE_LABELS = Object.freeze({
  STUDENT: '学生',
  TEACHER: '教师',
  LAB_ADMIN: '实验室管理员',
})

export const ALL_ROLES = [ROLES.STUDENT, ROLES.TEACHER, ROLES.LAB_ADMIN]
export const APPLICANT_ROLES = [ROLES.STUDENT, ROLES.TEACHER]
export const STATS_ROLES = [ROLES.TEACHER, ROLES.LAB_ADMIN]
export const ADMIN_ONLY = [ROLES.LAB_ADMIN]

export function roleLabel(role) {
  return ROLE_LABELS[role] || role || ''
}

/** 登录后各角色的首页 */
export function homePathFor(role) {
  if (role === ROLES.LAB_ADMIN) return '/admin/reservations'
  if (role === ROLES.TEACHER || role === ROLES.STUDENT) return '/equipment'
  return '/login'
}
