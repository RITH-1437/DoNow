<script setup lang="ts">
withDefaults(defineProps<{ size?: 'sm' | 'md' }>(), { size: 'md' })
</script>

<template>
  <span class="logo" :class="`logo-${size}`">
    <span class="logo-mark" aria-hidden="true">D</span>
    <span class="logo-word">Do<span>Now</span></span>
  </span>
</template>

<style scoped>
.logo {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--ink);
}

.logo-mark {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 12px;
  background: linear-gradient(145deg, var(--brand), #7c3aed);
  color: #fff;
  font-size: 1.05rem;
  box-shadow: 0 8px 18px -10px rgba(79, 70, 229, 0.9);
}

.logo-word {
  font-size: 1.22rem;
}

.logo-word span {
  color: var(--brand);
}

.logo-sm .logo-mark {
  width: 30px;
  height: 30px;
  border-radius: 10px;
  font-size: 0.9rem;
}

.logo-sm .logo-word {
  font-size: 1.05rem;
}
</style>
