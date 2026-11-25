<script setup lang="ts">
import { onLaunch, onShow, onHide } from "@dcloudio/uni-app";
onLaunch(() => {
  console.log("App Launch");
});
onShow(() => {
  console.log("App Show");
});
onHide(() => {
  console.log("App Hide");
});
</script>
<style>
page {
  --ul-bg: #f7f8f3;
  --ul-surface: #ffffff;
  --ul-surface-soft: #f0f4f0;
  --ul-text: #17251e;
  --ul-text-soft: #627168;
  --ul-border: #e1e7e2;
  --ul-primary: #247258;
  --ul-primary-strong: #1b624a;
  --ul-primary-soft: #dcefe4;
  --ul-coral: #eb745f;
  --ul-coral-soft: #ffe5de;
  --ul-blue: #4d83d1;
  --ul-blue-soft: #e2ebfb;
  --ul-sun: #e8ad3f;
  --ul-sun-soft: #fff0c9;
  background-color: var(--ul-bg);
  background-image:
    radial-gradient(circle at 94% 4%, rgba(232, 173, 63, 0.1), transparent 25%),
    radial-gradient(circle at 6% 38%, rgba(77, 131, 209, 0.06), transparent 22%);
  color: var(--ul-text);
}

.page {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 40rpx;
  box-sizing: border-box;
}

.input {
  width: 100%;
  height: 88rpx;
  padding: 0 24rpx;
  box-sizing: border-box;
  color: var(--ul-text);
  background-color: var(--ul-surface);
  border: 1px solid var(--ul-border);
  border-radius: 20rpx;
  font-size: 28rpx;
}

.primary-btn {
  width: 100%;
  height: 88rpx;
  line-height: 88rpx;
  margin-top: 40rpx;
  background-color: var(--ul-primary);
  color: #ffffff;
  font-size: 30rpx;
  font-weight: 600;
  border-radius: 22rpx;
  box-shadow: 0 10rpx 24rpx rgba(36, 114, 88, 0.18);
}

.primary-btn[disabled] {
  background-color: #cbd8d1;
  color: #f7faf8;
  box-shadow: none;
}

.sub-btn {
  height: 88rpx;
  line-height: 88rpx;
  padding: 0 32rpx;
  font-size: 26rpx;
  border-radius: 20rpx;
  background-color: var(--ul-primary-soft);
  color: var(--ul-primary);
}

.sub-btn[disabled] {
  color: #9eb3a8;
}

.link {
  color: var(--ul-primary);
  font-size: 26rpx;
}

.primary-btn::after,
.sub-btn::after {
  border: none;
}
</style>
