# Python

在设备端 Python 服务器上运行 Python 项目。WebView 指向本地端口。

## 导入项目并核对依赖

1. 在[高级功能](/zh/guide/more-features/about)开启后选 **创建应用 → Python**，选择项目目录。以 FastAPI 为例，`main.py` 中有 `app = FastAPI()` 时，入口模块是 `main:app`。
2. 对照识别结果核对框架和入口。在 `requirements.txt` 列出使用的第三方包，首次安装依赖时保持联网。
3. 预览一个已定义的路由。若根地址返回 404，先确认代码中是否定义了 `/`。若日志提示模块导入失败，再查入口路径和依赖。

![选择 Python 项目目录](../screenshots/python.jpg "mark:20,176,320,51")

## 核对启动入口

导入时会根据检测到的框架选择启动方式。FastAPI 项目使用 Uvicorn，Django 项目使用 Gunicorn。对于普通脚本，核对入口文件，例如 `app.py`。模块形式的入口要同时核对模块路径和应用对象名。

## 依赖安装失败怎么办？

- 先在[运行时管理](../more-features/runtime-management)确认 Python 已安装，再在[本地构建环境](../more-features/linux-environment)检查依赖安装工具。
- `requirements.txt` 为空、只有注释或只有 pip 选项时会跳过安装。报缺少模块时，检查依赖清单和项目目录里的 `.pypackages`。
- 使用原生扩展时，核对 Python 版本、Android 架构、所需的 `.so` 文件和加载顺序。电脑虚拟环境中的二进制包可能无法在手机上使用。
- 服务能启动但没有样式时，检查静态目录和资源路径。连接失败时检查[监听端口](../more-features/port-manager)。
