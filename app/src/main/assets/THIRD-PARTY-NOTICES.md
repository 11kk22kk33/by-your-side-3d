# 伴你左右 · 组件说明

## 大肥鱼的 3D 角色与预览

DeepSeek-Maid 1.0，原设计 © ZipZipPipe。模型由 KayaThyia 等制作，原 VRM 另列出 Claude Opus 5.5、GPT-6.1 Sol、GPT-6.2 Astra、Tripo、Gemini 4 Neon。DeepSeek 名称和鲸鱼图案归各自权利人所有。本角色为同人作品。

原始文件为项目已有的 DeepSeek_Maid_v1.0.vrm，来自 [KayaThyia / Acappella-AI-DesktopPet](https://github.com/KayaThyia/Acappella-AI-DesktopPet) 的 characters/deepseek-maid/。原始标注见 [VRM 1.0](https://vrm.dev/licenses/1.0/) 与 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)。原文件指定 personalNonProfit，要求署名并允许修改和再分发。

本版对原始角色进行了 GLB 转换、材质图集整理、骨骼与权重整理、姿态和表情适配，并新增十段动作。随附 dafeiyu.glb 及其渲染图按同一 CC BY-NC-SA 4.0 许可提供，限个人非商业用途。改编后分享须保留署名、标注修改、以相同许可分享。本项目没有沿用上游应用程序代码和第三方动作包。

## 中文语音

柴犬的短句采用 zf_xiaoni，大肥鱼采用 zf_xiaoyi。使用 [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) 和 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models) 的 kokoro-int8-multi-lang-v1_0 离线生成，已归一化并转为 Ogg Vorbis。模型许可为 Apache-2.0，见 assets/Apache-2.0.txt。应用不包含 Kokoro 模型或合成引擎。识别自检样本沿用 Microsoft Huihui Desktop 合成的测试音频。

## 中文本地识别

Vosk Android 0.3.75 和 vosk-model-small-cn-0.22 由 Alpha Cephei 提供，按 Apache License 2.0 使用。中文模型的内容保持原样，随包文件名改为 mandarin022.zip。来源见 [Vosk Android](https://github.com/alphacep/vosk-api) 和 [Vosk 模型目录](https://alphacephei.com/vosk/models)。

Java Native Access 5.18.1 由 JNA Contributors 提供，选用 Apache License 2.0。来源见 [JNA](https://github.com/java-native-access/jna)。完整许可收录在应用 assets/Apache-2.0.txt 和源码相同目录。

3.7 在原有大肥鱼改编模型上新增握手、击掌、点头、转圈、进食和碰撞六段骨骼与表情动画。模型和新增动作沿用 CC BY-NC-SA 4.0，限非商业用途。
