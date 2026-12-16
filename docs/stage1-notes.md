# 阶段 1：项目骨架

完成标志：GitHub Actions 编译成功，APK 装到手机上，四个 tab 能切换，设置页显示"数据库已就绪，预置检查清单模板 2 个"。

本项目**不需要装 Android Studio**：代码推到 GitHub，由 GitHub Actions 自动编译出签好名的 APK。

---

## 一、第一次配置（只做一次）

### 1. 配置签名 Secrets（必须先做）

打开 `github-secrets.txt`（单独发给你的，不在压缩包里），照着里面写的，在
GitHub 仓库 **ilcf/WeiLeMao → Settings → Secrets and variables → Actions → New repository secret**
新建 2 个 Secret（文件里还写了一个 `SIGNING_KEY_ALIAS`，已经不需要了，建了也没事，可以删掉）：

| Name | 内容 |
|-|-|
| `SIGNING_STORE_PASSWORD` | 文件里给的密码 |
| `SIGNING_KEYSTORE_BASE64` | 文件里那一整行很长的字符串 |

然后把 `weilemao-release.jks` 和 `github-secrets.txt` **备份两份**（网盘 + U 盘），备份完把下载目录里的删掉。

> 为什么非要配签名：Actions 每次编译如果用临时签名，每个 APK 的签名都不一样。手机会拒绝覆盖安装，只能先卸载，**卸载 = 数据全没**。
> 没配 Secrets 时编译会直接报错停止，就是为了防止你装上一个"以后没法升级"的包。

### 2. 把代码放进本地目录并推上去

1. 解压 `WeiLeMao-stage1.zip` 到 `C:\Projects\WeiLeMao`（注意 Windows 默认会多建一层同名文件夹，路径要改对）。
2. 在 `C:\Projects\WeiLeMao` 里打开终端（PowerShell 或 Git Bash）：

```bash
git init -b main
git remote add origin https://github.com/ilcf/WeiLeMao.git
git add .
git commit -m "阶段 1：项目骨架、Room 数据库、底部导航、自动编译"
```

3. 看 GitHub 上那个库是不是空的：
   - **完全空的**：`git push -u origin main`
   - **已经有 README 之类的文件**：先 `git pull origin main --allow-unrelated-histories --no-rebase`，有冲突就解决后再 commit，然后 `git push -u origin main`

### 3. 等编译、下载、安装

1. 打开仓库页面 → **Actions** → 点最新的那次"编译 APK"，等它变绿（第一次大约 5～10 分钟，之后有缓存会快一些）。
2. 页面最下面 **Artifacts** 里下载 `weilemao-buildN`（是个 zip，里面是 APK）。
3. 把 APK 传到手机安装（微信文件传输助手、数据线都行）。第一次装会提示"允许安装未知来源应用"，按提示允许。

以后每次改完代码，`git add . && git commit -m "说明" && git push`，等 Actions 变绿，下载新 APK **直接覆盖安装**即可，数据保留。

---

## 二、真机验证

| 操作 | 应该看到 |
|-|-|
| 打开 App | 桌面图标名字是"喂了猫"；首屏标题"今日"，底部 4 个 tab |
| 依次点 日历 / 客户 / 设置 | 每个 tab 显示对应标题和一句说明，选中的 tab 高亮 |
| 停在"设置"页 | 卡片显示"数据库已就绪，预置检查清单模板 2 个" |
| 手机切换深色模式 | 界面变成深色，文字依然看得清 |
| 手机设置里把字体调到最大 | 文字跟着变大 |
| 再推一次代码，装新 APK | 直接覆盖安装成功，不提示"签名不一致" |
| GitHub 仓库里看 `app/schemas/` 目录 | 第一次编译后，Actions 会自动提交 `1.json` 进来（提交人是 github-actions[bot]） |

**注意**：Actions 自动提交了 schema 之后，你本地就落后了一个提交。下次改代码前先 `git pull`，不然 push 会被拒（报 `rejected ... fetch first`）。养成习惯：**每次开工先 `git pull`**。

---

## 三、这阶段出现的新概念

**Room 实体（@Entity）和 DAO（@Dao）**：实体是一张表长什么样，一个 data class 就是一张表、一个字段就是一列。DAO 是"对这张表能做哪些操作"，你写方法名和 SQL，Room 编译时自动生成实现。

**外键（ForeignKey）的 CASCADE / SET_NULL / 默认**：CASCADE 是"爸爸删了儿子跟着删"（删上门单，它的照片记录跟着删）；SET_NULL 是"爸爸删了儿子那一栏清空"；不写就是默认的 NO_ACTION，"有儿子就不让删爸爸"。我们对客户、地址、猫都用了默认：有上门历史的删不掉，只能归档/停用，防止误删历史。

**KSP**：Kotlin 的代码生成工具。Room 靠它在编译时根据你的 @Dao 接口生成真正的数据库代码，所以 SQL 写错了是编译期报错（Actions 变红），不会等到手机上才崩。

**Room schema 导出（app/schemas）**：每个数据库版本的表结构都存成一份 JSON。以后数据库从 1 升到 2，对照 1.json 和 2.json 就知道要写什么 Migration。

**Flow / StateFlow**：Flow 是"会持续吐出新值的数据流"，DAO 返回 Flow 时，表里数据一变就自动推新结果。StateFlow 是一种永远有"当前值"的 Flow，适合给界面用。

**ViewModel**：给页面准备数据的地方。屏幕旋转、切深色模式时页面会重建，但 ViewModel 不会，数据不用重新查。页面只管把 ViewModel 给的数据画出来。

**AppContainer + LocalAppContainer**：手动依赖注入。数据库全 App 只建一个，放在 AppContainer 里；Compose 页面通过 `LocalAppContainer.current` 拿到它，再交给 ViewModel。

**类型安全导航**：用 `@Serializable data object TodayRoute` 当路由，跳转写 `navigate(TodayRoute)`。写错名字编译就报错。

**GitHub Actions + Secrets**：`.github/workflows/build.yml` 描述"推代码后在云端机器上做哪些步骤"。Secrets 是仓库里加密保存的变量，日志里会自动打码，签名密码放这里不会泄露到代码里。

**versionCode 自动递增**：Android 只允许版本号相同或更大的包覆盖安装。`app/build.gradle.kts` 里用 Actions 的编译序号当 versionCode，每次编译自动 +1。

---

## 四、Actions 编译失败怎么排查

点进变红的那次运行 → 点变红的步骤展开日志，**往上翻找第一个 `e:` 或 `FAILURE:` 或 `What went wrong:`**，把那一段连同上下几行发给我。

| 日志关键词 | 原因和处理 |
|-|-|
| `缺少签名 Secrets` | 第一节第 1 步没做完，或者 Secret 名字拼错（必须全大写、下划线） |
| 日志里一些字变成 `***` | GitHub 会把所有 Secret 的值在日志里打码。如果某个 Secret 的值是个常见词，日志里所有出现它的地方都会变星号 |
| `Keystore was tampered with, or password was incorrect` | `SIGNING_STORE_PASSWORD` 填错了，或 base64 那行没复制完整（首尾不要有空格） |
| `Plugin [id: ...] was not found` | 某个插件版本在仓库里不存在，发给我改版本号 |
| 提到 Kotlin 版本冲突 / `Compose compiler ... requires Kotlin` | Kotlin 和插件版本对不上，发给我，别自己乱改 |
| `e: file:///.../xxx.kt:12:5 Unresolved reference` | 代码问题，发给我那一行 |
| `[ksp] ... Cannot figure out how to save this field into database` | 实体里用了 Room 不认识的类型 |
| 自动提交 schema 那步报 `Permission denied` / `403` | 仓库 Settings → Actions → General → Workflow permissions 选 **Read and write permissions** |
| 本地 `git push` 报 `rejected ... fetch first` | Actions 自动提交过 schema，先 `git pull` 再 push |
| 手机安装提示"与已安装应用签名不一致" | 之前装过别的签名的版本（比如别处编译的），这一次只能先卸载再装；配好固定签名后不会再出现 |
| App 一打开就闪退 | 手机连电脑用 `adb logcat` 抓日志不方便的话，先告诉我是点哪里闪退的，阶段 2 我们加一个崩溃日志记录 |

---

## 五、阶段 1 代码回顾

1. **我这边没法真编译。** 我的工作环境连不上 Google 的依赖仓库，版本号是上网逐个核过的，第一次在 Actions 上编译仍可能有小问题，变红了把日志发给我。
2. **updatedAt 要靠调用方记得改。** 现在更新数据时要手动 `copy(updatedAt = System.currentTimeMillis())`，很容易忘。阶段 2 写第一个编辑页时，我会把它收到统一的保存方法里。
3. **删除会抛异常。** 客户/地址/猫有关联数据时删除会抛 `SQLiteConstraintException`。这是故意的（保护历史），但阶段 2 的界面必须 catch 住并提示"改为归档/停用"，不能让 App 崩。
4. **预置模板只在首次建库时写入。** 以后想改预置模板内容，对已经装了 App 的手机不会生效。
5. **门锁密码明文存在数据库里。** 只存本机、App 私有目录，别的 App 读不到，目前可以接受。但阶段 5 的 zip 备份里会带上它，到时候再决定要不要单独处理。
6. **没开混淆（isMinifyEnabled = false）。** APK 会大一点，对一个人用的 App 无所谓；少踩 Room/序列化混淆规则的坑。
7. **没有 Android Studio 意味着看不到实时日志。** 闪退时排查比较难。阶段 2 加一个简单的崩溃记录（把异常写进文件，设置页能查看/分享），给朋友试用时也用得上。
8. **Actions 的 Artifacts 默认保留 30 天。** 要长期留存某个给朋友的正式版本，自己另存一份 APK。
