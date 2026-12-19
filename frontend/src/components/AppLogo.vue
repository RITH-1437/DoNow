<script setup lang="ts">
withDefaults(defineProps<{ size?: 'sm' | 'md'; imageSrc?: string | null }>(), {
  size: 'md',
  imageSrc: null,
})
</script>

<template>
  <span class="logo" :class="`logo-${size}`">
    <img
      v-if="imageSrc"
      :src="imageSrc"
      class="logo-image"
      alt=""
      aria-hidden="true"
    />
    <span v-else class="logo-mark" aria-hidden="true">
      <svg viewBox="0 0 24 24" fill="none">
        <path
          d="M5.5 12.4l3.9 3.9L18.7 7"
          stroke="currentColor"
          stroke-width="3.1"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
      </svg>
    </span>
    <span class="logo-word">Do<span>Now</span></span>
  </span>
</template>

<style scoped>
.logo {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: var(--ink);
  font-weight: 800;
  letter-spacing: -0.03em;
}

.logo-image {
  width: auto;
  height: 42px;
  object-fit: contain;
  filter: drop-shadow(0 7px 12px rgba(15, 23, 42, 0.14));
}

.logo-mark {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  border-radius: 12px;
  background: linear-gradient(145deg, var(--lime-bright), var(--lime));
  color: #0f172a;
  box-shadow: 0 10px 22px -14px rgba(132, 204, 22, 0.9);
}

.logo-mark svg {
  width: 23px;
  height: 23px;
}

.logo-word {
  font-size: 1.24rem;
  line-height: 1;
}

.logo-word span {
  color: var(--lime-mid);
}

.logo-sm .logo-mark {
  width: 32px;
  height: 32px;
  border-radius: 10px;
}

.logo-sm .logo-image {
  height: 34px;
}

.logo-sm .logo-mark svg {
  width: 19px;
  height: 19px;
}

.logo-sm .logo-word {
  font-size: 1.06rem;
}
</style>
