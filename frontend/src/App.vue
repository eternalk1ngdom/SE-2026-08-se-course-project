<template>
  <div class="app-shell">
    <header class="app-header">
      <div class="brand">银龄复诊助手</div>
      <nav class="nav-links">
        <router-link to="/" class="nav-btn">语音/对话办理</router-link>
        <router-link to="/plan" class="nav-btn">我的复诊计划</router-link>
        <router-link to="/family" class="nav-btn">家属协同端</router-link>
      </nav>
    </header>
    <main class="app-main">
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.app-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
.app-header {
  background: var(--elder-primary);
  color: #ffffff;
  padding: 16px 28px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.brand {
  font-size: var(--elder-font-xl);
  font-weight: 800;
}
.nav-links {
  display: flex;
  gap: 12px;
}
.nav-btn {
  color: #ffffff;
  text-decoration: none;
  padding: 10px 18px;
  border-radius: 8px;
  border: 2px solid rgba(255, 255, 255, 0.5);
  font-size: 18px;
  font-weight: 700;
}
.nav-btn.router-link-active {
  background: #ffffff;
  color: var(--elder-primary);
}
.app-main {
  max-width: 960px;
  width: 100%;
  margin: 24px auto;
  padding: 0 16px;
  flex: 1;
}
</style>
