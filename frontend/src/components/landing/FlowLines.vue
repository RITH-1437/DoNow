<template>
  <svg
    class="flow-lines"
    viewBox="0 0 640 380"
    fill="none"
    preserveAspectRatio="none"
    aria-hidden="true"
  >
    <path
      class="flow-path flow-path-a"
      d="M-20 300C80 300 90 214 190 214S330 158 430 158 560 84 660 84"
    />
    <path
      class="flow-path flow-path-b"
      d="M-20 340C110 340 151 258 262 258S420 198 522 198 604 144 670 144"
    />
    <circle class="node node-a" cx="190" cy="214" r="4.5" />
    <circle class="node node-olive" cx="430" cy="158" r="4.5" />
    <circle class="node node-a" cx="262" cy="258" r="3.5" />
    <circle class="node node-olive" cx="522" cy="198" r="3.5" />
  </svg>
</template>

<style scoped>
.flow-lines {
  width: 100%;
  height: 100%;
  overflow: visible;
  pointer-events: none;
}

.flow-path {
  fill: none;
  stroke-width: 1.35;
  stroke-dasharray: 5 9;
  opacity: 0.72;
  animation: flow-dash 9s linear infinite;
}

.flow-path-a {
  stroke: var(--lime);
}

.flow-path-b {
  stroke: var(--olive);
  opacity: 0.55;
  animation-duration: 13s;
  animation-direction: reverse;
}

.node {
  fill: var(--surface);
  stroke-width: 1.5;
}

.node-a {
  stroke: var(--lime);
}

.node-olive {
  stroke: var(--olive);
}

@keyframes flow-dash {
  to {
    stroke-dashoffset: -140;
  }
}

@media (prefers-reduced-motion: reduce) {
  .flow-path {
    animation: none;
  }
}
</style>
