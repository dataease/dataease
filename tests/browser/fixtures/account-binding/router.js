import { createRouter, createWebHashHistory } from "vue-router_2";

const router = createRouter({
  history: createWebHashHistory(),
  routes: [{ path: "/:pathMatch(.*)*", component: {} }],
});
// Run the initial permission guard explicitly in main.js as before.
export default {
  currentRoute: router.currentRoute,
  replace: router.replace,
  push: router.push,
  beforeEach(guard) {
    window.bindingGuard = guard;
  },
  afterEach() {},
};
