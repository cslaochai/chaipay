<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()

const menus = [
  { path: '/dashboard', label: '运行总览' },
  { path: '/payments', label: '交易' },
  { path: '/chaipay', label: 'chaipay 支付' },
  { path: '/accounts', label: '支付账户' },
  { path: '/channels', label: '通道与路由' },
  { path: '/fx', label: '汇率与锁汇' },
  { path: '/settlement', label: '清算' },
  { path: '/recon', label: '对账' },
  { path: '/disputes', label: '拒付' },
  { path: '/ledger', label: '账本' }
]

const title = computed(() => route.meta?.title || 'chaipay')
</script>

<template>
  <el-container class="shell">
    <el-aside width="232px" class="nav">
      <div class="brand">
        <div class="mark">C</div>
        <div>
          <div class="name">chaipay · 汇道</div>
          <div class="desc">跨境支付编排与清算</div>
        </div>
      </div>

      <el-menu :default-active="route.path" router background-color="#0b1220" text-color="#c3cddd"
        active-text-color="#ffffff" class="menu">
        <el-menu-item v-for="m in menus" :key="m.path" :index="m.path">{{ m.label }}</el-menu-item>
      </el-menu>

      <div class="nav-foot">
        <div>模拟通道环境</div>
        <div class="ver">v1.0.0 · H2 本地库</div>
      </div>
    </el-aside>

    <el-container>
      <el-header height="56px" class="topbar">
        <div class="crumb">
          <span class="dot"></span>
          <span>{{ title }}</span>
        </div>
        <div class="env">
          <el-tag size="small" type="warning" effect="plain">SIMULATION</el-tag>
          <span class="muted">所有渠道均为本地模拟，Stripe 适配器预留</span>
        </div>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.shell {
  height: 100%;
}

.nav {
  background: var(--nav);
  color: #c3cddd;
  display: flex;
  flex-direction: column;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 18px 14px;
}

.mark {
  width: 32px;
  height: 32px;
  border-radius: 8px;
  background: linear-gradient(135deg, #1f6feb, #14b8a6);
  color: #fff;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.name {
  color: #fff;
  font-weight: 600;
  font-size: 14px;
}

.desc {
  font-size: 11px;
  color: #7f8da3;
  margin-top: 2px;
}

.menu {
  border: none;
  flex: 1;
}

.menu .el-menu-item {
  height: 42px;
  line-height: 42px;
  font-size: 13px;
}

.menu .el-menu-item.is-active {
  background: #17304f !important;
  border-left: 3px solid #1f6feb;
}

.nav-foot {
  padding: 14px 18px 18px;
  font-size: 11px;
  color: #7f8da3;
  border-top: 1px solid #16233a;
}

.nav-foot .ver {
  margin-top: 4px;
  color: #58677e;
}

.topbar {
  background: #fff;
  border-bottom: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--brand);
}

.env {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.main {
  padding: 0;
  overflow-y: auto;
}
</style>
