# Native 抽奖后端（Issue #113）

本实现使用两张 InnoDB 表，所有业务接口注册在 Native `ServerScope` 中。没有 JVM 实现、定时开奖任务或前端页面。旧 Prize DTO、API、资源声明、空的 ScreenPrice 页面及注册已删除；活动票价 `ActivityPrice` 属于日历业务，保留。

## 部署

1. 在 MySQL 8 执行一次 [migrations/113_lottery.sql](migrations/113_lottery.sql)。新表独立于旧抽奖数据，不自动删除旧表或生产数据。
2. 在现有服务端配置 JSON 中增加 `lottery.seedKey`，值为安全生成的 32 字节密钥的 64 位十六进制文本。示意结构为 `{"lottery":{"seedKey":"<64 hex characters>"}}`，不使用这个占位值部署。可用 `openssl rand -hex 32` 生成，妥善备份并限制访问。配置不会写入公开响应。
3. 为需要操作抽奖的账号增加 `UserPrivilege.VIP_LOTTERY`（128）权限位，保留其他权限位。旧主题管理员权限不再授权抽奖操作。
4. 按现有 Linux Native 链路构建、发布：`./gradlew :ylcs-app:server:serverPublish`。先迁移、配置密钥，再发布服务。

密钥缺失或格式错误时，发布和未完成的开奖会失败。密钥必须跨重启保留；有待开奖活动时不要更换密钥。本期没有密钥轮换接口。加密复用公共 XChaCha20 实现（24 字节随机 nonce + 32 字节密文，112 位 hex），解密后必须核对发布承诺才可开奖。

## 规则与状态

- `rules` 包含标题、活动说明、领取说明、报名截止时间、预计开奖时间、最低银币、最低等级、账号创建时间上限及有序奖项列表。一个奖项包含名称、奖品说明和名额。
- `minCoin` 对应现有 `user.coin`，`minLevel` 使用 `UserLevel.level(user.exp)`。报名时读取并锁定账号数据，仅检查门槛，不扣银币、不发资产。人工扣银币由运营独立处理。
- `accountCreatedBefore` 可为空；非空时为 `yyyy-MM-dd HH:mm:ss`，与现有 `user.createTime` 一样使用服务端本地时间，账号创建时间等于上限也可报名。其他新接口和新表中的时间统一使用 UTC epoch 毫秒，不依赖 MySQL session 时区。若服务器调整时区，应先处理历史账号时间的解释问题。
- `PUBLISHED` 发布即开放报名，`serverTime >= rules.joinDeadline` 时禁止新增报名，等待管理员封存。预计开奖时间仅作提示。
- `SEALED`：截止后管理员固定名单及人数、摘要。封存后不能取消。
- `DRAWN`：管理员手动开奖，结果、操作时间及种子在同一事务提交后公开。没有报名也能正常结算；人数不足时按奖项顺序填满前面的名额，其余空缺。每个 UID 最多报名及中奖一次。
- `CANCELLED`：仅封存前可取消，必须填写原因，保留全部历史报名。发布后没有规则编辑和删除接口，录错时取消后用新请求号重新发布。

`lottery.rules`（含奖项）、`winners` 均为 JSON；承诺、名单摘要、种子、状态及操作审计字段均在活动表中。`lottery_entry` 只存 `(lotteryId, uid, joinedAt)`。中奖状态通过活动表中的中奖 UID 推导，无需逐人更新状态。

## 接口

接口沿用项目 API POST 协议及 `@APIParam` 命名，返回类型位于共享模块 `data.rachel.lottery`。公开快照 `Lottery` 含规则、承诺、算法版本、状态、审计信息、服务端时间和已产生的证明材料，不包含加密种子或发布请求号。

| 接口 | 参数 | 权限与结果 |
| --- | --- | --- |
| `ApiLotteryList` | `state: LotteryState?`, `beforeId`, `num` | 公开；按 ID 倒序，返回活动摘要 `items`、`nextId` 和 `serverTime`，可筛选已开奖。`PUBLISHED` 同时包含报名中及截止待封存 |
| `ApiLotteryDetail` | `lotteryId`, `token: String?` | 公开；返回活动快照和报名总人数，传有效登录态时附本人报名记录，中奖结果在 `lottery.winners` 中按 UID 查找 |
| `ApiLotteryJoin` | `token`, `lotteryId` | 登录；UID 来自登录态，返回本人 UID 和原始报名时间；已报名重试优先返回原记录，包括截止、封存、开奖或取消后 |
| `ApiLotteryPublish` | `token`, `request: { requestId, rules }` | 抽奖管理员；请求号为 1–64 位英文字母、数字、下划线或连字符；同一操作者及请求号重试返回原活动，即使提交了不同规则 |
| `ApiLotterySeal` | `token`, `lotteryId` | 抽奖管理员；截止后固定名单，返回活动快照；重复封存或开奖后再封存返回已有结果 |
| `ApiLotteryDraw` | `token`, `lotteryId` | 抽奖管理员；只允许已封存活动，返回已开奖快照，重复调用返回原结果 |
| `ApiLotteryProof` | `lotteryId`, `afterUid`, `num` | 公开；返回活动快照及按 UID 升序的 `participants: [{uid, name}]`、`nextUid`；报名期间也可查看，名单此时会增长 |
| `ApiLotteryCancel` | `token`, `lotteryId`, `reason` | 抽奖管理员；取消已取消活动返回原结果，不覆盖原原因 |

列表初始 `beforeId = Int.MAX_VALUE`，参与者初始 `afterUid = 0`；后续使用返回游标，为空时结束。两类分页的 `num` 范围为 1–100。参与者仅公开 UID 和当前昵称；昵称可变且不参与验算，账号被删除时昵称可为空。不要把证明接口扩展为公开账号私密资料。

报名错误区分活动不存在、活动取消、报名截止、银币不足、等级不足、账号创建时间不符；未登录或登录过期沿用现有授权错误。所有管理接口在同一事务读取管理员权限，独立校验 128 权限位。

## 并发与重试

报名事务先对活动行 `FOR SHARE`，再读本人历史报名；尚未报名时锁定用户行以检查门槛，并在写入前检查服务端截止时间；门槛失败时再用当前读核对并发请求是否已成功报名。首次查报名不加 gap lock，避免不存在的报名记录导致并发插入互锁；插入使用主键去重，冲突后用当前读返回获胜事务的凭证。报名不更新活动计数。等待活动或用户锁后会重新检查时间，已在截止前完成检查的报名可能稍后提交。

封存、开奖、取消对活动行 `FOR UPDATE`，等待所有已进入的报名事务提交。封存名单使用当前读，避免 MySQL REPEATABLE READ 旧快照漏掉刚提交的报名。封存后不再允许新增报名，因此公开分页可完整重建固定名单。开奖在排他锁下重算规则承诺与封存摘要，并原子提交中奖记录、公开种子、状态及审计字段。发布通过操作者行排他锁及 `(createdBy, publishRequestId)` 唯一键保证幂等。数据库异常回滚整个操作，网络超时后可使用原请求重试。

## v1 公开验算协议

实现见共享 `LotteryProtocol`，客户端或外部工具可以独立复算，无 JVM API。所有输入先转为字符串字段，每个字段编码为 **4 字节大端 UTF-8 字节长度 + UTF-8 字节内容**，按序拼接后 SHA-256。所有整数用无前导零十进制（0 为 `0`），摘要及种子用小写 64 位 hex。每次哈希的首字段是下列域名，协议版本为 1。

| 目的 | 首字段 | 后续字段（依次） |
| --- | --- | --- |
| 规则摘要 | `ylcs-lottery-v1:rules` | title、description、claimInstructions、joinDeadline、scheduledDrawAt、minCoin、minLevel、accountCreatedBefore（空值为空串）、奖项数；再按奖项顺序依次追加 name、description、count |
| 种子承诺 | `ylcs-lottery-v1:commitment` | 活动 ID、规则摘要、种子 |
| 名单摘要 | `ylcs-lottery-v1:participants` | 人数、按整数升序排列的每个 UID |
| 排序值 | `ylcs-lottery-v1:rank` | 活动 ID、规则摘要、名单摘要、种子、该 UID |

发布时生成 32 字节安全随机种子，加密保存，公开规则摘要及种子承诺。封存后公开固定人数、名单摘要；名单始终通过分页公开。开奖对每个 UID 计算排序值，按小写 hex 字典序升序排列（等价于摘要的无符号字节序），排序值相同时按 UID 升序。按规则中的奖项顺序和名额依次分配。

用户取得完整 UID 名单后可调用 `LotteryProtocol.verify(lottery, uids)`；验证包含版本、规则摘要、种子承诺、人数、名单摘要及完整中奖结果。用户应另行核对自己此前保存的发布承诺、封存摘要和报名 UID。服务端权限持有者仍可提前试算或拒绝开奖；此协议遵循一期受信服务端范围，没有引入外部随机源。

## 验证

共享 `commonTest` 包含独立 Python SHA-256 固定向量、UTF-8、最大 UID、名单顺序不变性、空池、未填满奖项、单人单次中奖、非法输入、截止边界和证明材料篡改用例。可在配置好的环境运行 `:ylcs-app:cs:desktopTest` 与 `:ylcs-app:cs:linuxTest`，并编译 `:ylcs-app:server:compileKotlinLinux`。

发布前还应在测试 MySQL 8 与 Native 服务端验证：重复及并发发布、同 UID 与不同 UID 并发报名、在截止期间等待锁的请求、并发封存/开奖/取消、事务失败回滚与超时重试、重启后解密开奖、全部公开接口不泄漏未公开种子及账号私密字段。单元验算测试不代替这些集成检查。
