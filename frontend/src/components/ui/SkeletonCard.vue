<script setup lang="ts">
withDefaults(defineProps<{ lines?: number }>(), { lines: 3 })
</script>

<template>
  <div class="skeleton-card card" aria-hidden="true">
    <div class="skeleton skeleton-icon"></div>
    <div class="skeleton skeleton-title"></div>
    <div
      v-for="line in lines"
      :key="line"
      class="skeleton skeleton-line"
      :style="{ width: `${92 - line * 8}%` }"
    ></div>
  </div>
</template>

<style scoped>
.skeleton-card {
  padding: 20px;
}

.skeleton-icon {
  width: 38px;
  height: 38px;
  border-radius: 12px;
}

.skeleton-title {
  width: 44%;
  height: 14px;
  margin: 18px 0 14px;
}

.skeleton-line {
  height: 10px;
  margin-bottom: 8px;
}
</style>
