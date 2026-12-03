# pdf_invoice V3.0.2 — Spring Boot + LibreOffice

Silkroad24 固定服务费账单的电子发票生成服务。一个后端支持本地浏览器、公司内网服务器及现有 WinForms/ERP 的 REST API 集成。复用 V2 Java 核心；目标格式 ZUGFeRD / Factur-X、EN 16931、PDF/A-3b、内嵌 `factur-x.xml`。

**交付状态：完整项目源码、配置、构建与部署脚本；尚未构建可执行 JAR 或 Docker 镜像。** 本环境可运行 Java 21 与 LibreOffice，但没有 Maven，且 Maven Central DNS/网络不可用。依赖完整编译、Spring Boot 启动、Mustang/PDFBox 集成、正式 EN 16931/PDF/A-3 验证及 Windows/Docker 环境测试均须在 IT 开发机完成。`sample/` 是 V2 的草稿演示 PDF/XML，不是 V3 通过验证的正式发票，不得发送。`tests/core-results.txt` 是本次真实核心回归测试结果；测试日期 17.09.2026 仅为合成数据，不能用于正式开票。

## 1. 技术栈与范围

- Java 21 LTS、Maven 3.9.x、Spring Boot 4.0.10、Spring Security、Spring MVC、Mustangproject 2.26.0、PDFBox 3.0.8、LibreOffice Headless。
- Maven 多模块：`invoice-core` 不依赖 Spring，`invoice-web` 负责认证、网页、API、任务记录和文件存储。未来可接入桌面程序或 ERP，而不必重写核心。
- 前端采用本地 HTML/CSS/JavaScript，不依赖外部 CDN、Node.js、Thymeleaf 或 Bootstrap；这是为降低部署依赖而采用的简化实现。
- 当前支持原附件固定 `Sheet4` 单行文本单元格模板、Silkroad24 GmbH、德国境内正常应税服务费、EUR、19%/7%、Stk. 单位、30 天付款条件。拒绝不符合模板的数据、公式、多行、免税、Reverse Charge、贷项、预付款等不支持的业务，不会尝试猜测。真实服务日期必须由财务确认。
- 采用同一份 Excel 快照进行 XML 生成与临时 Excel 排版、PDF 渲染、Mustang 合规验证、PDFBox 字段比对及附件字节比对。原始文件不修改；已配置校验全部通过才开放下载，失败只留错误记录。
- 初版为单实例、单授权财务账号、单任务同步处理；浏览器批量逐份调用。无数据库，无异步持久化队列、无多租户/用户级隔离。全体使用同一账号意味着能看到同一套任务和发票。仅用于可信财务人员的封闭试运行，正式多用户需接入 SSO、授权和审计。不要公开暴露。

## 2. Windows 本地启动（推荐首先执行）

1. 安装 JDK 21（https://adoptium.net/）、Maven 3.9.x（https://maven.apache.org/download.cgi）、LibreOffice（https://www.libreoffice.org/download/download-libreoffice/）。验证 `java -version` 与 `mvn -version`，Maven 使用 Java 21。
2. 解压项目，打开根目录终端，运行 `build.bat` 或 `mvn -B clean package`。首次编译需要联网获取依赖。
3. 生成 `invoice-web/target/pdf_invoice.jar`（Spring Boot 可执行 JAR，包含运行时依赖）。没有生成时不要进入下一步。
4. 运行 `start.bat`，默认 LibreOffice 为 `C:\Program Files\LibreOffice\program\soffice.com`；如安装位置不同，按实际路径设置 `LIBREOFFICE_PATH`。
5. 浏览器访问 `http://127.0.0.1:8080`。默认用户名 `invoice`；未设置固定密码时，Spring Boot 在启动日志中打印临时开发密码。可在启动前设置环境变量（以下为 CMD，使用实际强密码替换）：

```bat
set "INVOICE_USER=invoice"
set "INVOICE_PASSWORD=REPLACE_WITH_STRONG_PASSWORD"
set "LIBREOFFICE_PATH=C:\Program Files\LibreOffice\program\soffice.com"
start.bat
```

如果直接运行 `java -jar invoice-web\target\pdf_invoice.jar`（而非脚本），使用 `SPRING_SECURITY_USER_PASSWORD` 设定密码。不要把密码写入源码或提交版本库。登录后选择电脑本地 Excel，或选择服务器 `data/xlsx/` 目录里的原始账单。单份账单缺少 B18 时可在网页输入真实日期；批量请先逐份填写 B18，不允许给多个账单套用同一个服务日期。

## 3. Linux / Windows Server JAR 部署

Linux:

```sh
./build.sh
export LIBREOFFICE_PATH=/usr/bin/libreoffice
export INVOICE_DATA_DIR=/srv/pdf_invoice/data
export INVOICE_USER=invoice
# 通过受保护的环境变量注入 INVOICE_PASSWORD 或 SPRING_SECURITY_USER_PASSWORD
./start.sh
```

用有权限的专用非 root 服务账号运行。默认监听 127.0.0.1:8080；同机反向代理可以转发。远端访问前配置公司内网/VPN、HTTPS、访问控制、资源限制和备份。若确需监听服务器网卡，设置 `SERVER_ADDRESS=0.0.0.0` 并在防火墙/代理限制来源；绝不能将裸 HTTP Basic 或登录密码传输到公网。HTTPS 生产部署设置 `SERVER_SERVLET_SESSION_COOKIE_SECURE=true`，同时配置代理转发和服务安全。Windows Server 可用受控服务管理器运行同一 JAR，不需要员工安装 Java/LibreOffice；只在服务器安装运行环境。

迁移时可直接将已构建 `pdf_invoice.jar`、整个 `data/` 及配置复制至另一台安装了兼容 Java/LibreOffice 和字体的服务器，无需 IDE/Maven。首次在目标服务器必须验证 PDF 版式和校验器。为了保持原模板打印位置，必须固定 LibreOffice 和相同或度量兼容字体；不同字体或系统可能触发 PDF 区域校验拦截。

## 4. Docker 部署（不必单独安装 Java/Maven/LibreOffice）

在 Docker 主机解压项目；首次镜像构建需要访问 Maven Central、镜像仓库和 apt 仓库。

```sh
cp .env.example .env
# 编辑 .env，设置强密码。限制文件读取权限。
chmod 600 .env
# Linux bind mount: non-root container uses UID/GID 10001
sudo chown -R 10001:10001 data
# 若从公司共享文件夹读取模板，请单独设置合理权限，不要使用 chmod 777。
docker compose up -d --build
docker compose logs -f
```

浏览器访问宿主机 `http://127.0.0.1:8080`（默认仅映射环回地址）。远程办公通过公司批准的 HTTPS 反向代理或 VPN 访问。compose 使用非 root 容器用户、CPU/内存限制、禁止提权，数据挂载到 `/data`。不要将原始账单烘焙进镜像；`.dockerignore` 排除了 `data` 和 `sample`。正式部署前固定基础镜像 digest、LibreOffice/字体版本、限制转换任务出网、进行文件解析安全评估，并测试实际镜像。当前 Dockerfile 与 compose 仅完成静态检查，未执行构建。

停止：`docker compose down`；保留 `data`。迁移方法见第 8 节。

## 5. 操作和数据目录

- 浏览器支持多选上传或多选服务器已有文件；单份处理请求同步返回任务结果，批量为顺序执行（最多 30 份/批）。服务只接收一个转换任务；其他并发生成请求返回 HTTP 429，重试前先看任务列表，避免重复请求。
- 文件限制：XLSX 小于 10 MB，ZIP 各条目及总解压大小有限制；拒绝公式、宏、外部工作簿/嵌入对象及非 mailto 外部关系。仅信任已审核模板和授权上传者；这不是通用安全沙箱。
- 每个任务使用 UUID 隔离。LibreOffice 独立临时 profile，转换超时 180 秒。Mustang 验证未设置强制超时；大任务需监控。客户端超时不代表服务器未完成，请先查询任务。
- 重复发票号根据开票公司 + 发票号码创建持久化登记（哈希 key），成功后保留。失败且未产生 PDF 时释放，允许修正重试。进程意外终止可能留下 RUNNING 和 claim，需由 IT 与财务核对后人工恢复；不可自动删除登记来绕过重复开票。
- 审核通过的 PDF 使用与 XLSX 一样的文件基名；为避免服务器文件重名，文件放在每个任务自己的 `pdf/` 目录，**不写入共享的扁平 pdf 文件夹**。下载文件名同 Excel。

```
data/
  xlsx/                         # 服务器待处理 Excel，可由财务放入
  jobs/<UUID>/                  # 每次处理一个独立任务
    xlsx/<原始文件名>.xlsx       # 原始快照
    pdf/<原始文件名>.pdf         # 校验通过后才产生
    logs/run-*/                 # XML、PDF、LibreOffice、文本校验日志
    progress.log
    failure.log                 # 失败才有
    job.properties              # 持久化任务信息
  registry/<SHA256>.txt         # 防重复登记
```

不支持已批准发票自动覆盖、更正/冲销或删除；需要财务确定相应流程后扩展。数据不因重启丢失；文件级持久化不是自动符合 GoBD 的归档系统，需要公司额外建立不可篡改、权限、保留期限、备份、恢复、审计制度。

## 6. API 调用（WinForms / ERP）

默认账号使用 Spring Security 表单登录或 HTTP Basic。所有 POST 保留 CSRF 防护，不要关闭。非浏览器客户端：先 Basic GET `/api/csrf`，保留 `Set-Cookie` 的会话 cookie，再将返回的 `headerName`/`token` 作为请求头发送，并继续使用 Basic 认证。服务器跨域调用应走后端代理，不开放任意 CORS。

| Method | Path | 说明 |
|---|---|---|
| GET | /api/csrf | CSRF headerName/token，保存 cookie |
| GET | /api/files | 服务器 xlsx 文件名列表 |
| POST | /api/invoices/generate | multipart: file, serviceDate（可选）|
| POST | /api/invoices/local | form-urlencoded: filename, serviceDate（可选）|
| GET | /api/jobs | 最近 100 条任务 |
| GET | /api/jobs/{id} | 单任务状态 |
| GET | /api/invoices/{id}/pdf | 下载原名 PDF |
| GET | /api/invoices/{id}/xml | 下载 XML |
| GET | /api/invoices/{id}/report | 下载 Mustang PDF 验证报告 |

生成成功 HTTP 201；校验拦截 HTTP 422（返回 id、state=BLOCKED、message）；无效请求 400、未找到 404、并发忙 429。成功响应包含 `id,name,state,message,created,invoiceNumber,serviceDate`。`APPROVED` 只表示配置的技术校验通过，不代表财务审批或税务保证。API 不返回尚未通过校验的 PDF。批量客户端逐份调用，不存在额外的批量 REST endpoint。

`deploy/api-example.sh` 为 curl+jq 客户端，自动获取 CSRF、上传、根据 job id 下载同名 PDF。可按同样协议用 C# HttpClientHandler.CookieContainer、Basic 认证和 MultipartFormDataContent 对接。远程必须使用 HTTPS。示例密码通过环境变量提供；不要提交密码。

## 7. 测试与上线验收

本次完成：Java 21 编译无外部依赖的核心子集，真实模板解析、金额及缺失日期拦截、VAT 格式修正、XML 构建、LibreOffice 实际转换、A4 单页、文本关键金额核对、POM/YAML/JS/shell 静态检查。实际结果见 `tests/core-results.txt`。

尚未完成：完整 Maven 编译、JUnit 测试运行、Spring Boot 端点和登录/CSRF、Mustang/PDFBox 完整封装验证、Docker 构建以及 Windows/远程部署。项目含 `JobStoreTest`，联网开发机执行 `mvn clean verify`；在实际环境用财务确认的真实服务日期进行端到端验收。至少测试：

1. 登录、未授权访问、CSRF 错误、恶意路径、空文件、非 XLSX、压缩包异常、重复发票；确认拒绝。
2. 正常单份与多个文件顺序处理，税率 19%/7%，真实服务日期，确认源 Excel 未变更。
3. 校验失败（PDF 文本区域、XML、PDF/A、缺数据等）不开放 PDF 下载；日志可追溯。
4. 完整 Mustang 验证报告、独立 EN16931/PDF/A-3 验证工具交叉验证；在 Acrobat 中提取 factur-x.xml，逐项核对原数据与 PDF。必要时德国税务师确认实际业务类型。
5. 重启后查看任务与重复开票登记，测试恢复备份；确认前后端访问控制及敏感日志权限。
6. 迁移至目标服务器，使用固定字体和 LibreOffice 版本复测。必须完成完整依赖兼容测试和安全审计后再上线。

## 8. 迁移和备份

停止旧服务、备份整个 data（jobs、registry、xlsx 同一时间点）、保存配置与镜像或 JAR 版本。Docker 可用 `docker save -o pdf-invoice-3.0.2.tar pdf-invoice:3.0.2`，新服务器 `docker load -i pdf-invoice-3.0.2.tar`；将备份和 compose/.env 恢复到新服务器，设置文件权限及密钥，再 `docker compose up -d --no-build`。不要同时让两套实例共享数据目录；目前不支持集群及网络共享盘并发语义。恢复后验证任务下载、重复登记、重新转换、日志和访问控制。公司应根据法规、GDPR 与跨境数据要求选择部署地区及归档系统。

## 9. 官方依赖资料

- Spring Boot 4.0: https://docs.spring.io/spring-boot/4.0/reference/using/build-systems.html
- Mustang Validator: https://central.sonatype.com/artifact/org.mustangproject/validator/2.26.0
- Mustangproject: https://www.mustangproject.org/
- PDFBox: https://pdfbox.apache.org/
- LibreOffice: https://www.libreoffice.org/
- FeRD: https://www.ferd-net.de/
- BMF FAQ: https://www.bundesfinanzministerium.de/Content/DE/FAQ/e-rechnung.html

原模板字段映射参见 `tests/V2-core-reference.md` 中第 4 节，其余 V2 安装命令不适用于本项目。

## V3.0.1 编译兼容性修订

针对 Invoice.java 第9行及 Xml.java 第26、30行的语法报错，将 record 和 instanceof 模式匹配改为普通类及显式类型转换；同时改造 Preview、Job，保留原访问方法、Job JSON getter 及值相等语义。仍要求 Maven 实际运行在 JDK 21。执行 mvn -version 确认 Java version / runtime，检查 JAVA_HOME 与 PATH。若仍失败，提供 Maven 的首个错误以及 mvn -version 输出。此修订已通过 JDK 21 核心回归，完整 Maven 构建未验证（本环境没有 Maven）。


## V3.0.2 — PDF/A-3b 修订与 Windows 环境设置

- 基于 V3.0.1，合并 PdfCheck 动态表头/区域定位补丁；保留严格行号、金额及附件校验，不改成 contains 放行明细。
- LibreOffice 每个任务独立 profile/user/registrymodifications.xcu，设置 SelectPdfVersion=3，再以 pdf:calc_pdf_Export 导出，不传 JSON 参数，规避 Windows 引号问题。
- MustangService 用 PDFBox 读取 XMP，经 namespace-aware DOM 检查 PDF/A part=3、conformance=B（支持 RDF 元素和属性），再使用 ZUGFeRDExporterFromA3。最终 Mustang 验证及 PDF/XML 一致性校验仍保留。XMP 标识不等于完整 PDF/A 合规认证。
- Processor 在任务日志保存 source.pdf、source-xmp.xml（若存在）、完整 error.txt 异常堆栈，以及原有校验报告。source.pdf 为未封装的中间文件，不可对外发送；日志包含敏感财务数据，应限制访问并按公司保留政策处理。
- Windows build.bat / start.bat 调用 java-env.bat，默认使用已提供的 D:\Program Files\jdk21\jdk21.0.13_1。其他电脑可设置 PDF_INVOICE_JAVA_HOME 环境变量覆盖此路径。仅改变当前脚本环境，不影响其他 Java 8 项目。
- 更新 Maven 模块版本、Docker 镜像标签为 3.0.2。停止旧服务后备份并迁移整个 data 目录（保留历史任务及重复发票登记），不要同时运行两套实例。已成功的发票不可为测试随意重新开具。

### 本次实测

Java 21.0.12.1 + LibreOffice 25.2.3.2 Linux，使用原 Excel 模板和仅供测试的虚拟服务日期，核心读取、金额、XML、临时工作簿及 PDF 转换成功。通过 pdfinfo 读取中间 PDF 的 XMP 确认为 part=3、conformance=B，单页 A4。详见 tests/core-results.txt。

尚未实际执行完整 Maven 构建（当前环境无 Maven 及第三方依赖）、Windows BAT、Spring Boot 启动、动态 PDFBox 校验、Mustang 封装和最终合规验证。sample 中旧演示文件仍是草稿，不是 V3.0.2 正式输出。不要将测试日期用于真实账单。生产使用前须完成完整测试。

### Windows 操作

在新目录解压，先停止旧服务，备份原 data；在项目目录 PowerShell 执行 .\build.bat，成功后执行 .\start.bat。若 JDK 路径不同，先执行 `$env:PDF_INVOICE_JAVA_HOME = '你的JDK21路径'`。打开 http://localhost:8080 ，输入真实服务日期再测试。若仍失败，请提供最新任务日志中的 libreoffice.log、source-xmp.xml、error.txt，必要时提供脱敏 source.pdf。
