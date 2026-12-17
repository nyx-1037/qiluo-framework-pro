<script setup lang="ts">
// 「PRO」品牌徽章（七洛框架Pro 全局标识）：渐变胶囊底 + 白字加粗斜体，
// 遵循 GoogleDesignForQiLuo token：近零阴影、紧凑尺寸、随主题主色（--ql-primary）双主题自适应，
// 渐变深端用 color-mix 就地取主色调暗（与 BrandHero 描边思路一致，不引入第二套品牌色）
withDefaults(defineProps<{ size?: 'sm' | 'md' | 'lg' }>(), { size: 'sm' })
</script>

<template>
  <span class="pro-badge" :class="`pro-${size}`">PRO</span>
</template>

<style lang="scss" scoped>
.pro-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 1px 6px;
  border-radius: 6px;
  font-family: 'JetBrains Mono', monospace;
  font-style: italic;
  font-weight: 800;
  letter-spacing: 0.05em;
  line-height: 1.3;
  color: #fff;
  // 防御：宿主标题（如 hero-title）的 text-shadow 不应渗入徽章
  text-shadow: none;
  white-space: nowrap;
  user-select: none;
  background: linear-gradient(
    135deg,
    var(--ql-primary, #4285f4),
    color-mix(in srgb, var(--ql-primary, #4285f4) 60%, #1a237e)
  );
}

.pro-sm {
  font-size: 9px;
}

.pro-md {
  font-size: 11px;
  padding: 2px 8px;
}

.pro-lg {
  font-size: 14px;
  padding: 3px 12px;
  border-radius: 8px;
}
</style>
