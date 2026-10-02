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
  background-color: #f6f7fb;
}

.page {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 40rpx;
}

.input {
  width: 100%;
  height: 88rpx;
  padding: 0 24rpx;
  box-sizing: border-box;
  background-color: #ffffff;
  border-radius: 16rpx;
  font-size: 28rpx;
}

.primary-btn {
  width: 100%;
  height: 88rpx;
  line-height: 88rpx;
  margin-top: 40rpx;
  background-color: #4a6cf7;
  color: #ffffff;
  font-size: 30rpx;
  border-radius: 16rpx;
}

.primary-btn[disabled] {
  background-color: #b4bff0;
  color: #ffffff;
}

.sub-btn {
  height: 88rpx;
  line-height: 88rpx;
  padding: 0 32rpx;
  font-size: 26rpx;
  border-radius: 16rpx;
  background-color: #eef1fe;
  color: #4a6cf7;
}

.sub-btn[disabled] {
  color: #a6adf0;
}

.link {
  color: #4a6cf7;
  font-size: 26rpx;
}
</style>
