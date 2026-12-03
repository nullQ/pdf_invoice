# pdf_invoice 2.0.0 — Java + LibreOffice

适用于原始 Silkroad24 GmbH 的固定 `Sheet4` 单行德国境内应税服务费账单模板。输出目标是 ZUGFeRD 2 / Factur-X、EN 16931、PDF/A-3b（嵌入 `factur-x.xml`）。只有 Mustang XML 与 PDF 验证报告全部通过、PDF 字段检查及内嵌 XML 逐字节比对通过后才发布到 `pdf/`。

## 1. 下载后如何运行（Windows）

开发机需要：

- JDK 21 LTS（https://adoptium.net/），确保 `java -version` 与 `javac -version` 显示 21。
- Maven 3.9.x（https://maven.apache.org/download.cgi），确保 `mvn -version` 使用 JDK 21。
- LibreOffice（https://www.libreoffice.org/download/download-libreoffice/）。推荐安装同一版本及模板所用字体，避免打印位置变化。

首次 Maven 构建需要互联网，以下载依赖；运行时无需访问在线电子发票服务。请先由 IT 审查依赖版本与安全公告。

解压后打开项目根目录，双击 `build.bat`，或在命令行运行：

```bat
mvn clean package
build.bat
```

`build.bat` 生成 `dist/` 发布目录，内含应用 JAR、依赖 `lib/`、配置和输入输出目录。请勿仅复制主 JAR 而遗漏 `lib/`。如果直接用 IDE，打开 `pom.xml`，将工作目录设置为项目根目录，使用 Java 21，运行 `com.silkroad24.invoice.Main`。

在 `dist/config.properties` 配置 LibreOffice 路径（请使用正斜杠）：

```properties
libreoffice.path=C:/Program Files/LibreOffice/program/soffice.com
```

双击 `dist/run.bat`，点击“选择 Excel 文件并生成 PDF”，可多选 `dist/xlsx/` 中的 .xlsx；如果缺少实际服务日期，程序询问 `dd.MM.yyyy`。请由财务确认真实日期后输入。所有校验通过才在 `dist/pdf/` 生成同名 PDF，不自动覆盖已有文件。

命令行运行方式（B18 必须已经填写）：

```bat
run.bat --file "Rechnung Nr. RG20260918(1).xlsx"
```

Linux/macOS 可使用 `build.sh`、`run.sh`，按实际系统调整 `config.properties` 中的 `libreoffice.path`。当前 Linux 核心测试使用 `libreoffice` 命令。

## 2. 打包为独立 Windows EXE

在 Windows 开发机先运行 `build.bat`，再运行 `package-windows.bat`。脚本使用 JDK 21 的 jpackage 生成 app-image（不是 MSI 安装包），目标路径 `packaged/pdf_invoice/pdf_invoice.exe`，包含 Java 运行时及依赖。员工不必单独安装 Java/Maven，也无需配置 PATH，但仍需要 LibreOffice。脚本尚未在 Windows 验证，正式分发前请测试启动、目录定位、配置读取及完整发票生成；不要把程序放在无写权限的目录。重复打包请先备份/移走旧的 `packaged/pdf_invoice`，避免误覆盖员工账单。

## 3. 源码结构

```
pdf_invoice_java/
  pom.xml
  config.properties
  build.bat / run.bat / package-windows.bat
  build.sh / run.sh
  src/main/java/com/silkroad24/invoice/
    Main.java            Swing 界面和批处理
    Processor.java       全流程编排、日志、拦截和发布
    ExcelTemplate.java   固定模板 OOXML 读取与临时副本更新
    Invoice.java         数据模型、日期、IBAN 与 BigDecimal 金额核对
    CiiXml.java          EN 16931 / CII 数据映射
    Xml.java             安全 DOM 解析及序列化
    LibreOffice.java     独立用户配置目录和有超时的 PDF/A 转换
    MustangService.java  直接调用 Mustang Java API 封装及校验
    PdfCheck.java        PDFBox 字段/区域检查及 XML 附件比对
  xlsx/                  原始模板（未修改）
  pdf/                   正式输出目录（初始为空）
  logs/                  各次执行的详细校验日志（初始为空）
  sample/                上次交付的草稿电子发票，仅供查看格式
  tests/                 核心测试与实际测试记录
```

本项目不再需要 .NET Framework、独立 Mustang CLI JAR、Poppler 或 Microsoft Excel。Mustang `validator` 2.26.0 与 PDFBox 3.0.8 在 `pom.xml` 中锁定，采用分离的运行时 JAR 而非重新 shade，避免验证器资源冲突。为避免改写 Excel logo、绘图对象和打印细节，本版没有引入 Apache POI：固定模板使用 JDK ZIP + 安全 DOM 读取，并只更新 `xl/workbook.xml`和 `xl/worksheets/sheet1.xml`。不支持任意 Excel 表格；这不是通用 XLSX 发票解析器。

## 4. 字段映射（基于附件原始模板）

| 单元格 | 含义 | CII / EN 16931 |
|---|---|---|
| B14 | 发票号码 | BT-1 |
| F12 | 开票日期 | BT-2 |
| B18 | 实际服务日期（新增） | BT-72 |
| E3/E4/E5 | 卖方名称/街道/邮编城市 | BT-27/35/38/37 |
| A6/A7/A8/A9 | 买方名称/地址/德国 | BT-44/50/53/52/55 |
| E8 | 卖方电子邮件地址 | BT-34，EM |
| F13/F14/F15 | 卖方联系人/电话/邮件 | BT-41/42/43 |
| B15 | 卖方订单号 | BT-14 |
| B16 | 买方编号（可选） | BT-46 |
| B17 | 买方订单号（可选） | BT-13 |
| A21/B21/C21 | 行号/卖方商品编号/服务名 | BT-126/155/153 |
| D21/E21/F21/G21 | 数量/单位/单价/净额 | BT-129/130/146/131 |
| G23/E24/G24/G25 | 净额/税率及税基/税额/含税应付额 | BT-109/119/110/112/115 |
| B28 | 付款条件 | BT-20 |
| A40 | IBAN/BIC | BT-84/86 |
| A41 | VAT ID 和注册信息备注 | BT-31/22 |

固定假设：发票类型 380，币种 EUR，付款方式 58（SEPA 转账），计量单位 H87，税类别 S，未发生预付款、折扣或附加费。请德国财务确认适用场景及付款方式，不允许将其他业务类型直接套用。税率限 19% 或 7%。Excel 中当前数据为文本格式（如 `2.792,50`），要求继续按此格式填写，避免小数精度、前导零和日期格式歧义；公式、隐藏行列、未知非空单元格、多行明细及其他模板均拒绝。买方 VAT ID 并非本模板标准应税场景必填字段；不应虚构。

原始样本中 G24 为 `€ 1.061.15`：只有在能证明它恰好等于系统按净额和税率计算的结果时，程序才自动将临时副本修正为 `€ 1.061,15`，并记录修复。其他金额错误一律阻止。原始工作簿不修改。新增 A18=`Leistungsdatum:`、B18=真实服务日期，临时副本打印区域 A1:G41、A4 纵向一页。临时文件在处理后尽力删除；日志含发票数据，应限制访问并遵守公司保留制度。

## 5. 校验及错误处理

1. 输入文件限制为程序 xlsx/ 目录，不处理 `~$` 临时文件，检查模板、必要字段、金额和日期。
2. 用同一份 Excel 快照生成 CII XML 和用于 PDF 的临时工作簿。先进行 XML 标准验证。
3. LibreOffice 导出 PDF/A-1b 输入；PDFBox 核对单页 A4、主要字段与固定表格区域。布局改变、缺字、缺字段等均可能被拦截；若实际机器字体、LibreOffice 版本导致偏移，需要重新校准 `PdfCheck.java` 区域，不能直接关闭检查。
4. 通过 Mustang API 封装，生成目标 PDF/A-3b + Factur-X。再次调用 Validator 检查 PDF 与 XML 的独立状态及总体报告；警告也拦截，notice 保留供审阅。
5. PDFBox 再次核对最终 PDF 内容，并提取内嵌 `factur-x.xml` 与生成的 XML 逐字节比较。
6. 验证全部通过后才写入同名 PDF。不自动发送邮件，也不代替税务审核。请将正式生成文件转入公司的合规发票归档系统。

失败日志在 `logs/run-.../error.txt` 及相应验证报告，批处理错误汇总在 `logs/errors.log`。验证报告本身并不能证明业务内容真实、税务适用或满足所有德国法律义务。当前按固定模板设计的字段与区域核对，不是对任意 PDF 和 XML 的通用语义一致性验证。重复开票编号管理应由财务或 ERP 保证；程序仅防止同名输出覆盖。

## 6. 本次实际测试及限制（重要）

已在当前 Linux 环境使用 JDK 21 编译、执行 `Xml`、`Invoice`、`ExcelTemplate`、`CiiXml`、`LibreOffice` 及 `tests/CoreSmoke.java`。实测附件读取、金额 5585.00/1061.15/6646.15、税额格式修正、缺失服务日期、无效日期、错误金额拦截、XML 生成与临时 Excel 副本输出。LibreOffice 实际生成一页 A4 PDF，已人工查看渲染版式。测试中 17.09.2026 为纯粹模拟服务日期，未经财务确认；测试 PDF 不作为正式发票分发。`sample/` 中的是前次交付的明确标记 ENTWURF 的演示 PDF 和 XML，不是本 Java 项目通过 Mustang 验证后的最终输出。原始模板未填写实际服务日期，因此无法生成可发送的真实账单。

当前容器没有 Maven，且无法访问 Maven Central 下载依赖。Mustang/PDFBox 3 集成、完整 Maven 编译、最终 PDF/A-3 与 EN 16931 验证以及 Windows jpackage 打包尚未实测。项目源码和构建脚本已提供，但不应当作已验证可直接投产的 EXE。务必先完成真实日期录入、完整构建和独立校验（例如 FeRD 标准测试、veraPDF、适用的 EN 16931 校验及德国财务确认），检查输出效果，再投入使用。完整验证不通过时不要降低校验要求或发送草稿。

离线核心测试复现（Linux，需 JDK 21 和 LibreOffice）：

```sh
mkdir -p /tmp/pdf-invoice-core-classes
javac -encoding UTF-8 -d /tmp/pdf-invoice-core-classes \
  src/main/java/com/silkroad24/invoice/{Xml,Invoice,ExcelTemplate,CiiXml,LibreOffice}.java tests/CoreSmoke.java
java -cp /tmp/pdf-invoice-core-classes com.silkroad24.invoice.CoreSmoke \
  'xlsx/Rechnung Nr. RG20260918(1).xlsx' "$(mktemp -d)"
```

上面的花括号展开需要 bash。测试日期只用于测试。实际 PDF 与 XML 标准应以 `logs/` 中真实运行的校验报告为准。

## 7. 开发参考

- Mustangproject Java 库：https://github.com/ZUGFeRD/mustangproject/tree/core-2.26.0
- Mustang 2.26.0 Maven 依赖：https://central.sonatype.com/artifact/org.mustangproject/library/2.26.0
- PDFBox：https://pdfbox.apache.org/
- FeRD：https://www.ferd-net.de/
- 德国联邦财政部 E-Rechnung FAQ：https://www.bundesfinanzministerium.de/Content/DE/FAQ/e-rechnung.html
