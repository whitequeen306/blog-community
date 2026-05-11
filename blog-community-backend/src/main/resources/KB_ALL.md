## 暗房博客社区 AI练习室知识库（RAG 专用，不是通用八股）

目标：这份 KB 用于 "AI练习室" 出题检索。其内容刻意包含“项目真实锚点 + 内部规范”，让模型不检索就很难稳定生成合格题。

本 KB 采用卡片化结构：
1) PR-SPEC-*：内部出题规范（外部资料找不到）
2) PR-TOPIC-*：中文主题词典（提升召回，topic 只有一个字符串）
3) PR-CARD-*：知识点题卡（必须包含项目锚点、内部评分点、出题种子）

重要：
1) 生成的每道题 stem 必须以 `【KBID:PR-CARD-...】` 开头，且 KBID 必须来自本 KB 的某张 PR-CARD。
2) 禁止输出“纯定义/背诵题”。所有题都要围绕题卡中的“内部必提点/项目锚点”。
3) 如果语料不足（检索不到任何 PR-CARD），应拒绝出题并提示先补充语料。
4) 卡片之间必须空一行，单卡尽量 < 700 字（避免切块拆裂 KBID/评分点）。

---

PR-SPEC-001（出题 JSON 契约）
KBID: PR-SPEC-001
适用：本项目 /api/practice/papers/generate 出题。
题型仅允许：choice / judge / short。
输出必须为 JSON：{"questions":[...]}
字段约束：
- choice: 必须有 options 且长度=4；answer（若需要）用 A/B/C/D。
- judge: 必须有 options 且固定为 ["正确","错误"]；answer（若需要）只能是“正确/错误”。
- short: 禁止输出 options；answer（若需要）必须是简洁要点式。
结构性规则：questions 数组长度必须严格等于请求的题量。

PR-SPEC-002（难度在本练习室的内部定义）
KBID: PR-SPEC-002
easy：题干短，核心考“识别概念 + 指出一个风险点”；必须引用 1 个项目锚点词（类名/常量/key）。
medium：必须包含“一个陷阱点”与“一个工程化落地点”；必须引用 >=2 个项目锚点词。
hard：必须包含“多步骤推理/并发或一致性边界/失败模式”；必须引用 >=3 个项目锚点词；必须在题干末尾列出【评分点】清单（3-6 条）。

PR-SPEC-003（题干格式与 KBID 规则）
KBID: PR-SPEC-003
每道题 stem 第一段必须是：`【KBID:PR-CARD-XXXX】`。
禁止伪造 KBID；不得输出不存在于“参考语料”的编号。
题干中必须出现该题卡 Tags 里的至少 2 个中文关键词（便于检索对齐）。

PR-SPEC-004（禁忌与扣分项）
KBID: PR-SPEC-004
禁止：
- 纯概念背诵/百科式解释，不结合项目锚点。
- 题干与本 KB 无关的扩展（例如泛泛而谈“Redis 很快”）。
- 让候选人“自行补充背景”的开放题。
必须：
- 每题至少包含 1 个“项目锚点”（类名/常量/Key 前缀/固定返回码语义）。

---

PR-TOPIC-001（中文主题词典）
KBID: PR-TOPIC-001
Topic: 秒杀
Aliases: 抢券, 抢购, 下单, Lua脚本, Stream, 消费者组, pending
PreferCards: PR-CARD-REDIS-SECKILL-001, PR-CARD-REDIS-STREAM-001, PR-CARD-REDIS-LOCK-001, PR-CARD-SPRING-TX-001

PR-TOPIC-002
KBID: PR-TOPIC-002
Topic: 缓存
Aliases: 缓存穿透, 缓存击穿, 逻辑过期, TTL抖动, 互斥锁, 空值缓存
PreferCards: PR-CARD-REDIS-CACHE-001, PR-CARD-REDIS-CACHE-002, PR-CARD-REDIS-ARTICLE-LIST-001, PR-CARD-REDIS-SCAN-001

PR-TOPIC-003
KBID: PR-TOPIC-003
Topic: RAG
Aliases: 向量检索, VectorStore, Milvus, 召回, TopK, chunk, 切块
PreferCards: PR-CARD-RAG-RETRIEVAL-001, PR-CARD-RAG-CHUNK-001, PR-CARD-RAG-PROMPT-001

PR-TOPIC-004
KBID: PR-TOPIC-004
Topic: Agent
Aliases: 工具调用, Tool calling, 幂等, schema, 参数校验
PreferCards: PR-CARD-AGENT-TOOLS-001

PR-TOPIC-005
KBID: PR-TOPIC-005
Topic: 热门作者
Aliases: 热榜, ZSet, 排行榜, 粉丝数, 获赞
PreferCards: PR-CARD-REDIS-HOT-001

PR-TOPIC-006
KBID: PR-TOPIC-006
Topic: 文章列表缓存
Aliases: 首页列表, 列表缓存, 失效, TTL, 抖动
PreferCards: PR-CARD-REDIS-ARTICLE-LIST-001, PR-CARD-REDIS-SCAN-001, PR-CARD-REDIS-KEYS-001

PR-TOPIC-007
KBID: PR-TOPIC-007
Topic: 事务
Aliases: rollbackOnly, setRollbackOnly, @Transactional, 幂等
PreferCards: PR-CARD-SPRING-TX-001, PR-CARD-SPRING-TX-002, PR-CARD-SPRING-TX-003

PR-TOPIC-008
KBID: PR-TOPIC-008
Topic: 并发
Aliases: 线程池, CompletableFuture, ThreadLocal, 中断
PreferCards: PR-CARD-JAVA-CF-001, PR-CARD-JAVA-TL-001

---

PR-CARD-REDIS-SECKILL-001（Lua秒杀脚本：返回码语义 + 原子性边界）
KBID: PR-CARD-REDIS-SECKILL-001
Tags: 秒杀, 抢购, Lua脚本, 原子性, 返回码, 时间窗, 一人一单, 库存扣减
项目锚点:
- 文件：src/main/resources/lua/seckill.lua
- key 前缀：seckill:stock: / seckill:user: / seckill:begin: / seckill:end:
- Stream：stream:seckill:orders（XADD 写入 userId/voucherId/orderId）
- 返回码：0=成功；1=库存不足；2=每人限购1张；3=不在秒杀时间内；4=秒杀信息未初始化
内部必提点:
- 为什么 Lua 能保证校验 + 扣减 + 投递消息“同一条命令流”完成（单线程事件循环 + 脚本原子执行）。
- 原子性边界：Lua 只覆盖 Redis 内部状态变更，不覆盖 DB 落库；因此需要消费端幂等与补偿。
- 时间窗校验依赖 begin/end key 已写入（未初始化返回 4）。
出题种子:
- 选择题：给出返回码 3/4 的场景，问最可能的根因与修复点（要求说出 beginKey/endKey）。
- 判断题："Lua 原子性等价于端到端强一致"（要求结合 DB 落库否定）。
- 简答题：描述 seckill.lua 的四类失败码分别对应哪些 key 或条件（必须逐条写对）。

PR-CARD-REDIS-STREAM-001（Redis Stream 消费者组：g1/c1 与 pending-list）
KBID: PR-CARD-REDIS-STREAM-001
Tags: Stream, 消费者组, pending-list, ACK, XCLAIM, 消费重试, 阻塞读取
项目锚点:
- 类：com.blog.service.impl.SeckillServiceImpl
- 常量：GROUP_NAME="g1"，CONSUMER_NAME="c1"
- 初始化：initStreamGroup() createGroup(ReadOffset.latest())；遇 BUSYGROUP 走 add init 消息再创建
- 消费：block 2s，count(1)，ReadOffset.lastConsumed()
- pending：ReadOffset.from("0") 扫 pending-list，count(10)
内部必提点:
- 为什么需要处理 pending-list（消费者挂掉或处理异常导致未 ack）。
- 处理 pending-list 的风险：循环扫太快会打爆 Redis；需要 sleep/backoff（本项目 pending 异常分支 sleep 100ms）。
出题种子:
- 简答题：解释 lastConsumed 与 from("0") 的区别，并结合本项目说明 pending 的处理路径。

PR-CARD-REDIS-LOCK-001（分布式锁：Redisson tryLock 参数语义）
KBID: PR-CARD-REDIS-LOCK-001
Tags: 分布式锁, Redisson, tryLock, 看门狗, 幂等, 锁超时
项目锚点:
- 类：com.blog.service.impl.SeckillServiceImpl#createVoucherOrder
- 锁 key：lock:seckill:order:{userId}
- 调用：tryLock(1, 5, TimeUnit.SECONDS)
- 解锁：isHeldByCurrentThread() 再 unlock
内部必提点:
- waitTime=1s, leaseTime=5s 的含义与风险（业务超过 5s 会自动释放导致并发执行）。
- 为什么仍然需要 DB 侧幂等：voucherOrderMapper.countByUserAndVoucher 防重。
出题种子:
- 判断题："加了 Redisson 锁就不需要数据库唯一约束/幂等"。

PR-CARD-REDIS-CACHE-001（缓存穿透：空值缓存 + TTL 抖动）
KBID: PR-CARD-REDIS-CACHE-001
Tags: 缓存穿透, 空值缓存, TTL抖动, 雪崩, 缓存旁路
项目锚点:
- 类：com.blog.utils.RedisCacheClient
- 空值缓存：redis.set(key, "", emptyTtl)
- TTL抖动：jitter(ttl) => sec + Random[0, delta]，delta=min(30, sec/10)
内部必提点:
- 空值缓存的副作用：短期“真不存在”会缓存为 ""，需要选择合适 emptyTtl。
- 抖动的目的：避免大量 key 同时过期雪崩。
出题种子:
- 选择题：ttl=300s 时 delta=多少？（必须按 min(30, sec/10) 算出 30）。

PR-CARD-REDIS-CACHE-002（缓存击穿：互斥锁重建与删除锁）
KBID: PR-CARD-REDIS-CACHE-002
Tags: 缓存击穿, 互斥锁, setIfAbsent, 重建, 锁过期
项目锚点:
- 类：com.blog.utils.RedisCacheClient#queryWithMutex
- 加锁：setIfAbsent(lockKey, "1", lockTtl)
- 未拿到锁：sleep(50) 后重查一次缓存
- 解锁：redis.delete(lockKey)
内部必提点:
- 为什么“只重试一次”可能仍回源（高并发下）；如何用队列/单飞改进。
- delete 解锁不是严格安全锁（没有 value 校验），适合单 JVM/低风险互斥，分布式严格锁需 token + Lua。
出题种子:
- 简答题：指出本实现与“严格分布式锁”差异点（必须提 value 校验）。

PR-CARD-REDIS-ID-001（全局 ID：时间戳位移 + 当日自增序列）
KBID: PR-CARD-REDIS-ID-001
Tags: 分布式ID, 时间戳, 位运算, 自增序列, Redis INCR
项目锚点:
- 类：com.blog.utils.RedisIdWorker
- BEGIN_TIMESTAMP=1704067200（2024-01-01 00:00:00 UTC）
- COUNT_BITS=32
- 计数 key：icr:{keyPrefix}:{yyyy-MM-dd}
- 返回：(timestamp << 32) | sequence
内部必提点:
- 为什么 date 用本地日期但 timestamp 用 UTC 秒可能产生跨时区边界问题（面试追问点）。
出题种子:
- 判断题："序列号每天都会归零"（结合 icr:...:date）。

PR-CARD-SPRING-TX-001（事务：TransactionTemplate 幂等落库）
KBID: PR-CARD-SPRING-TX-001
Tags: 事务, TransactionTemplate, 幂等, 扣减库存, 一致性
项目锚点:
- 类：com.blog.service.impl.SeckillServiceImpl#createVoucherOrder
- 事务：transactionTemplate.execute(status -> { countByUserAndVoucher; decreaseStock; insert })
内部必提点:
- 事务里做“查重 + 扣减 + 落单”是为了把 DB 侧幂等与扣减放在同一事务。
- 与 Redis Lua 的边界：Lua 保证 Redis 状态原子，但 DB 需要单独事务保证。
出题种子:
- 简答题：解释为什么仍可能出现“Redis 已扣库存但 DB 未落单”的情况，以及如何补偿（必须提 Stream 消费重试/pending-list）。

PR-CARD-RAG-RETRIEVAL-001（本项目 RAG 检索链路：向量优先，DB 兜底）
KBID: PR-CARD-RAG-RETRIEVAL-001
Tags: RAG, 检索, 向量, Milvus, VectorStore, DB兜底, TopK
项目锚点:
- 类：com.blog.service.impl.practice.MilvusRetrievalService
- 行为：先 searchFromVectorStore(topic, topK)；无结果则 searchFallback(topic, difficulty, topK)
- 日志前缀：[practice-rag]
内部必提点:
- 为什么 topic 只有一个字符串会导致召回不稳（需要 PR-TOPIC 同义词和卡片 Tags）。
- 兜底检索是 like(topicTags/chunkText)，因此题卡必须包含可命中的中文关键词。
出题种子:
- 简答题：解释“向量命中但 metadata 缺 chunkId”会发生什么（PracticeChunkHit 的 chunkId 可能为 null）。

PR-CARD-RAG-CHUNK-001（切块策略：700/120 与空行分段）
KBID: PR-CARD-RAG-CHUNK-001
Tags: chunk, 切块, overlap, 空行分段, 召回噪声
项目锚点:
- 类：com.blog.service.impl.practice.CorpusChunkingService
- 参数：TARGET_CHUNK_SIZE=700，OVERLAP_SIZE=120
- 先按 \n{2,} 分段，再拼块；长段落走 substring 切片并 overlap
内部必提点:
- 为什么“卡片之间必须空一行”：否则可能被拼进同一 chunk，导致召回与引用混乱。
- 为什么每张卡尽量 <700 字：避免被拆分导致 KBID/评分点断裂。
出题种子:
- 选择题：overlap 的目的是什么？（必须提“跨 chunk 保留尾部上下文”而不是泛泛而谈）。

PR-CARD-AGENT-TOOLS-001（Tool 设计：结构化参数 + 幂等 + 可观测）
KBID: PR-CARD-AGENT-TOOLS-001
Tags: Agent, 工具调用, schema, 幂等, 超时, 重试, 日志
项目锚点:
- 类：com.blog.service.impl.ChatTools 使用 @Tool 注解声明工具
- ChatClient 配置：com.blog.config.ChatClientConfig#blogChatClient defaultTools(chatTools)
内部必提点:
- 工具入参必须结构化且可校验；写工具必须幂等（幂等键/去重表）。
- 工具失败时要拒绝“无依据回答”（本项目 ChatServiceImpl 对工具链异常直接返回固定提示）。
出题种子:
- 简答题：解释为什么“把安全交给模型”是错的，并给出最小的服务端校验清单。

PR-CARD-REDIS-KEYS-001（Key 命名与常量化：本项目 key 一览）
KBID: PR-CARD-REDIS-KEYS-001
Tags: RedisKeyConstants, key前缀, 命名规范, 分域, 版本化
项目锚点:
- 类：com.blog.constants.RedisKeyConstants
- 登录验证码：login:code:
- 文章缓存：cache:article:detail: / cache:article:list:
- 锁：lock:article:detail:
- 点赞/阅读：set:article:liked: / set:article:read:users:
- 关注集合：zset:following:
- 热榜：zset:hot:authors
- 秒杀：seckill:stock: / seckill:begin: / seckill:end: / stream:seckill:orders
内部必提点:
- 为什么常量化 key：避免散落魔法字符串导致“删错/查不到/监控碎片化”。
出题种子:
- 选择题：给出功能描述，让候选人选出对应 key 前缀（必须出现 RedisKeyConstants）。

PR-CARD-REDIS-SCAN-001（按模式删 key：SCAN + 批量 DEL）
KBID: PR-CARD-REDIS-SCAN-001
Tags: SCAN, 删除缓存, KEYS阻塞, 批量删除, 游标
项目锚点:
- 类：com.blog.utils.RedisKeyCleaner
- 默认参数：scanCount=200，deleteBatch=200
- 实现：RedisConnection.scan + connection.del(batch)
内部必提点:
- 为什么不用 KEYS：会阻塞 Redis 事件循环，放大延迟抖动。
- 批量 del 的意义：减少 RTT 和连接写放大。
出题种子:
- 简答题：解释 scanCount 与 deleteBatch 如何影响“延迟 vs 清理速度”。

PR-CARD-REDIS-ARTICLE-LIST-001（首页列表缓存：TTL 抖动与失效）
KBID: PR-CARD-REDIS-ARTICLE-LIST-001
Tags: 列表缓存, TTL抖动, 失效, cache:article:list, 雪崩
项目锚点:
- 类：com.blog.service.impl.ArticleServiceImpl#list
- key：cache:article:list:{categoryId}:{page}:{size}
- TTL：90 + Random[0,30] 秒
- 失效：RedisKeyCleaner.deleteByPattern(cache:article:list:*)
内部必提点:
- 为什么列表 TTL 很短：列表变化频繁，短 TTL 配合失效更稳。
出题种子:
- 判断题："只要设置了 TTL，就不需要显式失效"。

PR-CARD-REDIS-READ-001（阅读量去重：SET 记录读过的登录用户）
KBID: PR-CARD-REDIS-READ-001
Tags: 阅读量, 去重, Set, 原子更新, 回滚补偿
项目锚点:
- 类：com.blog.service.impl.ArticleServiceImpl#increaseReadCount
- key：set:article:read:users:{articleId}
- 流程：SADD 成功后再 DB read_count +1；DB 更新失败则 SREM 回滚
内部必提点:
- 为什么要回滚 SADD：避免 Redis 记录了“读过”，但 DB 没加阅读数，导致后续不再增长。
出题种子:
- 简答题：写出该流程的两个失败点及各自补偿动作（必须出现 SREM）。

PR-CARD-REDIS-HOT-001（热门作者榜：ZSET 分值与缓存旁路）
KBID: PR-CARD-REDIS-HOT-001
Tags: 热门作者, ZSet, 分值, 缓存旁路, 重建锁
项目锚点:
- ZSet：zset:hot:authors（member=userId, score=hot score）
- 缓存：cache:hot:authors:{limit}，TTL=10min
- 重建锁：lock:hot:authors:rebuild（10s）
- 增量更新：LikeServiceImpl 对 ZSet incrementScore(+1/-1)
- 兜底重建：HotServiceImpl#rebuildHotRankByLikes 全量按 sumLikeCountByUserId 重建
内部必提点:
- 热榜的最终一致性：点赞写路径更新 ZSet，读路径缓存榜单，空榜时重建。
出题种子:
- 简答题：解释为什么需要 lock:hot:authors:rebuild（避免并发重建）。

PR-CARD-SPRING-TX-002（事务回滚标记：rollbackOnly 的业务含义）
KBID: PR-CARD-SPRING-TX-002
Tags: rollbackOnly, setRollbackOnly, 事务, 幂等, 去重插入
项目锚点:
- 类：com.blog.service.impl.ArticleServiceImpl#purchase
- 行为：articlePurchaseMapper.insertIgnore 失败时，如果 couponApplied 则 TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()
内部必提点:
- rollbackOnly 的目的：避免“优惠券已消耗但购买记录未写入”这种半成功。
- insertIgnore 的语义：并发下可能已存在购买记录，业务选择返回“已购买”而不是报错。
出题种子:
- 判断题："insertIgnore 返回 0 一定是异常"。

PR-CARD-SPRING-TX-003（AOP 代理与 self-invocation：事务/异步失效点）
KBID: PR-CARD-SPRING-TX-003
Tags: AOP代理, self-invocation, @Transactional, 事务失效, 同类调用
项目锚点:
- 本项目存在多处 @Transactional：PracticeServiceImpl / ArticleServiceImpl / LikeServiceImpl / FollowServiceImpl
内部必提点:
- 只有“通过 Spring 代理调用”才会织入事务；同类内部直接调用可能绕过。
- 面试室内部口令：必须说出关键词 "绕过代理"。
出题种子:
- 简答题：给出一段同类内部调用的伪代码，问为什么事务不生效。

PR-CARD-JAVA-CF-001（CompletableFuture 默认线程池与上下文丢失）
KBID: PR-CARD-JAVA-CF-001
Tags: CompletableFuture, runAsync, 公共线程池, 上下文丢失, 异步失效
项目锚点:
- 类：com.blog.service.impl.FollowServiceImpl#delayedInvalidateFollowingSetCache
- 用法：CompletableFuture.runAsync(() -> { sleep; invalidateFollowingSetCache })（未指定自定义 Executor）
内部必提点:
- 默认线程池：可能跑在公共池，隔离性差；压测下可能互相影响。
- 上下文：traceId/MDC/SecurityContext 不会自动传播。
出题种子:
- 判断题："runAsync 不传 executor 一定会新建线程"。

PR-CARD-JAVA-TL-001（ThreadLocal 泄漏：线程池复用导致 value 常驻）
KBID: PR-CARD-JAVA-TL-001
Tags: ThreadLocal, 内存泄漏, 线程池复用, remove, 上下文
项目锚点:
- 本项目存在异步线程（秒杀单线程 ORDER_EXECUTOR、CompletableFuture.runAsync），线程复用更常见。
内部必提点:
- 必须说出："线程池复用 + 忘记 remove" 的组合才是风险点。
出题种子:
- 简答题：写出一个必须调用 remove 的场景，并说明不 remove 的后果。

PR-CARD-RAG-PROMPT-001（出题提示词：语料片段只取前 6 条）
KBID: PR-CARD-RAG-PROMPT-001
Tags: Prompt, 上下文预算, TopK, 截断, 片段数量
项目锚点:
- 类：com.blog.service.impl.practice.PracticePromptBuilder
- 行为：contexts.limit(6) 拼成参考语料
内部必提点:
- TopK 检索到的片段不等于都进 prompt；KB 里最关键的信息要靠“卡片化 + 前置”提高被取到概率。
出题种子:
- 简答题：为什么同一个 topic 检索到 12 条，但 prompt 只看见 6 条？如何优化（不得回答“多塞点”）。

---

PR-NOTE-001（出题时的模板提醒，供模型复述而非知识点）
KBID: PR-NOTE-001
若用户 topic 命中某个 PR-TOPIC 的 Aliases，应优先使用 PreferCards 的 PR-CARD 生成题。
每题 stem 必须包含：KBID + 至少 2 个 Tags 关键词 + 至少 1 个项目锚点。
