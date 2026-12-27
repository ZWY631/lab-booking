<template>
  <el-card class="page-card">
    <div class="toolbar">
      <el-input v-model="query.keyword" placeholder="账号 / 姓名 / 学号或工号" clearable style="width: 220px" @keyup.enter="search" />
      <el-select v-model="query.roleCode" placeholder="角色" clearable style="width: 150px">
        <el-option v-for="r in ALL_ROLES" :key="r" :label="roleLabel(r)" :value="r" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px">
        <el-option v-for="o in optionsOf(USER_STATUS)" :key="o.value" :label="o.label" :value="o.value" />
      </el-select>
      <el-select v-model="query.departmentId" placeholder="院系" clearable style="width: 180px">
        <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="reset">重置</el-button>
      <span class="spacer" />
      <el-button type="success" @click="openForm()">新增用户</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="username" label="登录账号" width="130" />
      <el-table-column prop="userNo" label="学号 / 工号" width="130"><template #default="{ row }">{{ row.userNo || '—' }}</template></el-table-column>
      <el-table-column prop="realName" label="姓名" width="110" />
      <el-table-column label="角色" width="120"><template #default="{ row }">{{ row.roleName || roleLabel(row.roleCode) }}</template></el-table-column>
      <el-table-column prop="departmentName" label="院系" min-width="130"><template #default="{ row }">{{ row.departmentName || '—' }}</template></el-table-column>
      <el-table-column prop="phone" label="联系电话" width="130"><template #default="{ row }">{{ row.phone || '—' }}</template></el-table-column>
      <el-table-column prop="email" label="邮箱" min-width="150"><template #default="{ row }">{{ row.email || '—' }}</template></el-table-column>
      <el-table-column label="状态" width="80"><template #default="{ row }"><StatusTag :dict="USER_STATUS" :value="row.status" /></template></el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openForm(row)">修改</el-button>
          <el-button link :type="row.status === 'ACTIVE' ? 'warning' : 'success'" :disabled="row.status === 'ACTIVE' && row.id === auth.user?.id" @click="toggleStatus(row)">{{ row.status === 'ACTIVE' ? '停用' : '启用' }}</el-button>
          <el-button link type="danger" @click="openReset(row)">重置密码</el-button>
        </template>
      </el-table-column>
      <template #empty><LoadErrorEmpty :loaded="loaded" :error="loadError" :kind="loadErrorKind" /></template>
    </el-table>
    <Pager v-model:page="query.page" v-model:size="query.size" :total="total" @change="load" />
    <p class="muted">角色在创建后不能修改。不能停用自己的账号。停用用户的历史预约和记录保留。</p>
  </el-card>

  <el-dialog v-model="formVisible" :title="form.id ? '修改用户' : '新增用户'" width="540px" destroy-on-close>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
      <el-form-item v-if="!form.id" label="登录账号" prop="username"><el-input v-model="form.username" maxlength="50" /></el-form-item>
      <el-form-item v-if="!form.id" label="初始密码" prop="password"><el-input v-model="form.password" type="password" show-password /></el-form-item>
      <el-form-item label="姓名" prop="realName"><el-input v-model="form.realName" maxlength="50" /></el-form-item>
      <el-form-item v-if="!form.id" label="角色" prop="roleCode">
        <el-select v-model="form.roleCode" style="width: 100%">
          <el-option v-for="r in ALL_ROLES" :key="r" :label="roleLabel(r)" :value="r" />
        </el-select>
      </el-form-item>
      <el-form-item v-else label="角色"><span>{{ roleLabel(form.roleCode) }}（不可修改）</span></el-form-item>
      <el-form-item label="学号 / 工号"><el-input v-model="form.userNo" maxlength="50" /></el-form-item>
      <el-form-item label="院系">
        <el-select v-model="form.departmentId" clearable style="width: 100%">
          <el-option v-for="d in departments" :key="d.id" :label="d.deptName" :value="d.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="联系电话"><el-input v-model="form.phone" maxlength="20" /></el-form-item>
      <el-form-item label="邮箱"><el-input v-model="form.email" maxlength="100" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="formVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>

  <el-dialog v-model="resetVisible" title="重置密码" width="440px">
    <p>用户：{{ resetRow?.username }} {{ resetRow?.realName }}</p>
    <el-input v-model="newPassword" type="password" show-password placeholder="新密码（6～32 位）" />
    <template #footer>
      <el-button @click="resetVisible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submitReset">确定</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import StatusTag from '../../components/StatusTag.vue'
import LoadErrorEmpty from '../../components/LoadErrorEmpty.vue'
import Pager from '../../components/Pager.vue'
import { USER_STATUS, optionsOf } from '../../constants/status'
import { ALL_ROLES, roleLabel } from '../../constants/roles'
import { listUsers, listDepartments, createUser, updateUser, changeUserStatus, resetUserPassword } from '../../api/user'
import { useAuthStore } from '../../stores/auth'
import { showError, showSuccess, messageOf } from '../../utils/feedback'

const auth = useAuthStore()
const query = reactive({ keyword: '', roleCode: '', status: '', departmentId: '', page: 1, size: 10 })
const rows = ref([])
const total = ref(0)
const departments = ref([])
const loading = ref(false)
const loaded = ref(false)
const loadError = ref('')
const loadErrorKind = ref('')
const saving = ref(false)

async function load() {
  loading.value = true
  try {
    const data = await listUsers({ ...query })
    rows.value = data?.list || []
    total.value = data?.total || 0
    loadError.value = ''
  } catch (err) {
    rows.value = []; total.value = 0
    loadError.value = messageOf(err); loadErrorKind.value = err?.kind || ''
    showError(err)
  } finally { loading.value = false; loaded.value = true }
}
function search() { query.page = 1; load() }
function reset() { Object.assign(query, { keyword: '', roleCode: '', status: '', departmentId: '', page: 1 }); load() }

const formVisible = ref(false)
const formRef = ref()
const emptyForm = () => ({ id: null, username: '', password: '', realName: '', roleCode: 'STUDENT', userNo: '', departmentId: '', phone: '', email: '' })
const form = reactive(emptyForm())
const rules = {
  username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入初始密码', trigger: 'blur' }, { min: 6, max: 32, message: '密码长度须为 6～32 位', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  roleCode: [{ required: true, message: '请选择角色', trigger: 'change' }],
}
function openForm(row) {
  Object.assign(form, emptyForm())
  if (row) Object.assign(form, { id: row.id, username: row.username, realName: row.realName, roleCode: row.roleCode, userNo: row.userNo || '', departmentId: row.departmentId ?? '', phone: row.phone || '', email: row.email || '' })
  formVisible.value = true
}
async function save() {
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    const base = { realName: form.realName, userNo: form.userNo || null, departmentId: form.departmentId || null, phone: form.phone || null, email: form.email || null }
    if (form.id) await updateUser(form.id, base)
    else await createUser({ ...base, username: form.username, password: form.password, roleCode: form.roleCode })
    showSuccess('保存成功')
    formVisible.value = false
    load()
  } catch (err) { showError(err) } finally { saving.value = false }
}

async function toggleStatus(row) {
  const next = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  try { await ElMessageBox.confirm(`确定${next === 'DISABLED' ? '停用' : '启用'}账号 ${row.username} 吗？`, '提示', { type: 'warning' }) } catch { return }
  try {
    await changeUserStatus(row.id, next)
    showSuccess('操作成功')
    load()
  } catch (err) { showError(err) }
}

const resetVisible = ref(false)
const resetRow = ref(null)
const newPassword = ref('')
function openReset(row) { resetRow.value = row; newPassword.value = ''; resetVisible.value = true }
async function submitReset() {
  if (newPassword.value.length < 6 || newPassword.value.length > 32) { showError('新密码长度须为 6～32 位'); return }
  saving.value = true
  try {
    await resetUserPassword(resetRow.value.id, newPassword.value)
    showSuccess('密码已重置')
    resetVisible.value = false
  } catch (err) { showError(err) } finally { saving.value = false }
}

onMounted(async () => {
  try { departments.value = (await listDepartments()) || [] } catch (err) { showError(err) }
  load()
})
</script>
