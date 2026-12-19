# 伴你左右

《伴你左右》让柴犬和大肥鱼住进你的房间。选一位搭子，它会记住你喜欢的陪伴方式，跟着你散步，抬头等你摸摸。专注时，它安静守着时间。完成任务，伸手和它击个掌吧！

## 体验方式

在 PICO 应用库中打开《伴你左右》，点「换一只」切换红白柴犬「搭子」和大肥鱼。打开「控制面板」即可使用陪伴、情绪、待办、语音和专注功能。收起面板后可直接点角色或拖动它。地面跟随依赖头显的空间数据与房间地面识别。

## 工程与版本

3.9 版沿用应用标识 com.example.deskpet.cel，版本代码为 12。应用库名称和待办通知标题共用 app_name。请勿卸载后再安装，以免丢失设备数据。

Gradle 工程使用 JDK 21、Android SDK 35 和 PICO Spatial SDK 6.3.4。在本机的 local.properties 配置 sdk.dir 与 spatial.tools.dir。可使用以下命令构建离线版本并运行测试。

~~~powershell
.\gradlew.bat assembleDebug testDebugUnitTest assembleRelease lintVitalRelease --init-script mirror.init.gradle
~~~

公开材料仅附离线构建。离线版支持本地指令和普通话听写。源码另含个人 AI 体验变体，可用 assembleAiClient 构建，绑定配置保存在设备端。原始密钥和私人配置均不随包提供。

大肥鱼改编模型限个人非商业体验，详见 THIRD-PARTY-NOTICES.md。
