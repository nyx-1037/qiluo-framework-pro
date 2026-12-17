<script setup lang="ts">
// 个人中心「服务授权」标签页：服务模块开通制（RAM 风格轻量授权）
// 基础模块（isBase=1）全账号默认开通且不可取消；服务模块可自助开通/取消（selfOpen=0 时仅管理员可操作）
// 变更后重拉 getInfo 同步权限集合（侧边栏锁标、按钮权限即时生效）
import { CheckmarkCircleOutline, OpenOutline, ShieldCheckmarkOutline, TimeOutline } from '@vicons/ionicons5'
import {
  closeUserModule,
  getUserProfileModules,
  openUserModule,
} from '@/api/system'
import type { ServiceModule } from '@/types/api'
import { useUserStore } from '@/stores/user'
import { formatTime } from '@/utils/format'

const userStore = useUserStore()
const modules = ref<ServiceModule[]>([])
const loading = ref(false)
const actionLoading = ref('')

async function loadModules() {
  loading.value = true
  try {
    const res = await getUserProfileModules()
    modules.value = res.data ?? []
  } finally {
    loading.value = false
  }
}

onMounted(loadModules)

// 开通服务：成功后重拉列表 + 重拉 getInfo（权限集合与菜单锁标即时同步）
async function handleOpen(mod: ServiceModule) {
  if (!mod.moduleKey) return
  actionLoading.value = mod.moduleKey
  try {
    await openUserModule(mod.moduleKey)
    window.$message?.success(`「${mod.moduleName}」已开通`)
    await Promise.all([loadModules(), userStore.getInfo()])
  } catch {
    // 错误提示已由响应拦截器统一弹出
  } finally {
    actionLoading.value = ''
  }
}

// 取消授权：二次确认（基础模块不可取消由后端兜底，前端先挡一层）
async function handleClose(mod: ServiceModule) {
  if (!mod.moduleKey) return
  if (mod.isBase === '1') {
    window.$message?.warning('基础功能为全账号保障能力，不可取消')
    return
  }
  window.$dialog?.warning({
    title: '取消授权',
    content: `取消后「${mod.moduleName}」的菜单与功能接口将立即不可用，确认取消授权？`,
    positiveText: '确认取消',
    negativeText: '再想想',
    onPositiveClick: async () => {
      actionLoading.value = mod.moduleKey ?? ''
      try {
        await closeUserModule(mod.moduleKey ?? '')
        window.$message?.success(`「${mod.moduleName}」已取消授权`)
        await Promise.all([loadModules(), userStore.getInfo()])
      } catch {
        // 错误提示已由响应拦截器统一弹出
      } finally {
        actionLoading.value = ''
      }
    },
  })
}

const baseModules = computed(() => modules.value.filter((m) => m.isBase === '1'))
const serviceModules = computed(() => modules.value.filter((m) => m.isBase !== '1'))

const openTypeText: Record<string, string> = { '1': '自助开通', '2': '管理员授权' }
</script>

<template>
  <n-spin :show="loading">
    <div class="modules-wrap">
      <!-- 基础模块：全账号保障，不可操作 -->
      <section class="module-group">
        <div class="group-title">
          <n-icon :component="ShieldCheckmarkOutline" :size="15" />
          基础功能
          <span class="group-sub">全账号默认开通，保障基础功能正常，不可取消</span>
        </div>
        <div class="module-grid">
          <div v-for="mod in baseModules" :key="mod.moduleKey" class="module-card is-base">
            <div class="card-head">
              <span class="card-name">{{ mod.moduleName }}</span>
              <span class="state-tag opened"><n-icon :component="CheckmarkCircleOutline" :size="12" /> 已开通</span>
            </div>
            <p class="card-desc">{{ mod.description || '—' }}</p>
          </div>
        </div>
      </section>

      <!-- 服务模块：按需开通/取消 -->
      <section class="module-group">
        <div class="group-title">
          <n-icon :component="OpenOutline" :size="15" />
          服务模块
          <span class="group-sub">按需自助开通，未开通的服务菜单将引导开通</span>
        </div>
        <div class="module-grid">
          <div v-for="mod in serviceModules" :key="mod.moduleKey" class="module-card" :class="{ opened: mod.opened }">
            <div class="card-head">
              <span class="card-name">{{ mod.moduleName }}</span>
              <span class="state-tag" :class="mod.opened ? 'opened' : 'closed'">
                {{ mod.opened ? '已开通' : '未开通' }}
              </span>
            </div>
            <p class="card-desc">{{ mod.description || '—' }}</p>
            <div class="card-foot">
              <span v-if="mod.opened" class="open-meta mono">
                <template v-if="mod.openTime">
                  <n-icon :component="TimeOutline" :size="12" />
                  {{ formatTime(mod.openTime) }}
                </template>
                <template v-if="mod.openType && openTypeText[mod.openType]">
                  · {{ openTypeText[mod.openType] }}
                </template>
              </span>
              <span v-else class="open-meta"></span>
              <n-button
                v-if="mod.opened"
                size="tiny"
                quaternary
                type="error"
                :disabled="mod.selfOpen !== '1'"
                :loading="actionLoading === mod.moduleKey"
                @click="handleClose(mod)"
              >
                取消授权
              </n-button>
              <n-button
                v-else
                size="tiny"
                type="primary"
                secondary
                :disabled="mod.selfOpen !== '1'"
                :loading="actionLoading === mod.moduleKey"
                @click="handleOpen(mod)"
              >
                {{ mod.selfOpen === '1' ? '立即开通' : '联系管理员' }}
              </n-button>
            </div>
          </div>
        </div>
      </section>
    </div>
  </n-spin>
</template>

<style lang="scss" scoped>
.modules-wrap {
  display: flex;
  flex-direction: column;
  gap: 24px;
  min-height: 240px;
}

.module-group {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.group-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ql-text);
}

.group-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--ql-text-muted);
}

.module-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}

// 扁平卡片：零阴影，仅边框 + 8px 圆角（对齐全局 .panel 规范）
.module-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 14px 16px;
  border: 1px solid var(--ql-border);
  border-radius: var(--ql-radius, 8px);
  transition: border-color 0.2s ease;

  &.opened {
    border-color: color-mix(in srgb, var(--ql-primary, #4285f4) 45%, transparent);
  }

  &.is-base {
    background: color-mix(in srgb, var(--ql-primary, #4285f4) 4%, transparent);
  }
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.card-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--ql-text);
}

.state-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  padding: 0 6px;
  font-size: 11px;
  line-height: 18px;
  border-radius: 4px;

  &.opened {
    color: var(--ql-primary);
    border: 1px solid color-mix(in srgb, var(--ql-primary, #4285f4) 40%, transparent);
  }

  &.closed {
    color: var(--ql-text-muted);
    border: 1px solid var(--ql-border);
  }
}

.card-desc {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: var(--ql-text-secondary);
}

.card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
}

.open-meta {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--ql-text-muted);
}
</style>
