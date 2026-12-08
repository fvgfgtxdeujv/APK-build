# 项目 ProGuard / R8 规则。
#
# 用户要求：不要额外写混淆/保留指令，使用 R8 自带默认行为
# （包括把类名混淆成 a/b/c/d 这类，属于“自带的”，要保留）。
#
# 因此本文件不写 -keep / -dontobfuscate / -dontoptimize 等任何自定义指令。
# Manifest 里声明的组件（Activity / Service）由 AGP 自动保留，无需手动 keep。
