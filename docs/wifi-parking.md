# 连接 WiFi 时暂停采样

> 状态：已定，随 0.10.0 落地。相关硬约束见 `AGENTS.md` §4.61；统计口径见 `statistics.md`。

## 1. 要解决的问题

连着家里、公司或商场的 WiFi 时，人一定在某个小范围内。这个范围内采到的点只有
GPS 漂移和纠偏，对「今天走了哪条路」没有信息量。而每一次采样在室内都可能空搜
GNSS 十几到几十秒——这部分电是纯浪费。

因此：**WiFi 连着就彻底停放，断开就恢复。**

## 2. 为什么不是「更深一档休眠 + 运动唤醒」

早期想过把停放做成 `SLEEP` 的加强版（比如 2 小时一次心跳 + 显著运动唤醒）。
不成立：在 WiFi 覆盖内，人本来就会拿着手机来回走，`TYPE_SIGNIFICANT_MOTION`
会不停触发，每一次都要恢复订阅、补一个点、再判回静止。醒来一次就浪费一次，
比一直睡着更费电，还会产生一堆没有意义的点。

停放必须**连运动传感器一起注销**，不能保留「一动就醒」。

## 3. 行为

| 当前 | 条件 | 结果 |
|---|---|---|
| 记录中 | 连着 WiFi 且持续 **60 秒** | 进入停放 |
| 停放 | WiFi 断开且持续 **60 秒** | 解除停放，恢复采样 |
| 停放 | 手动暂停 / 停止 | 立即离开停放，按原逻辑走 |
| 手动暂停 / 停止 | 连 WiFi | 不参与停放判定 |
| 任意 | 设置里关掉「连上 WiFi 时暂停记录」 | 立即解除停放，此后不再判定 |

停放期间：

- **停止**：定位订阅（`LocationManager` listener 移除）、显著运动传感器
  （`cancelTriggerSensor`）、看门狗的「很久没有新定位」判定（`FixSilence`）。
- **保留**：前台服务（通知栏仍显示状态）、被动网络回调
  （`registerDefaultNetworkCallback`，系统本来就在维护连接，几乎不耗电）。

停放是 `RecordingState.RECORDING` 下的**子状态**，不是新的记录状态：
用户意图仍然是「在记录」，只是这段时间没有信息量。

## 4. 判定规则

### 4.1 「连着 WiFi」的定义

**设备上任一网络 `hasTransport(TRANSPORT_WIFI)` 为真**，不读 SSID、不扫描。

不能只看默认网络：公司内网没有外网时，系统可能把默认网络切到蜂窝，那样会误判成
「没连 WiFi」。也不能按 SSID 判断：读 SSID 需要位置权限，还会把家庭网络名写进
判定逻辑，而产品规则是「任何 WiFi 都停」。

### 4.2 稳定期

进入 60 秒、退出 60 秒，两者对称。稳定期过滤三类误判：

- 电梯口、楼下、地库造成的短时掉线；
- mesh 换 AP、路由器重启造成的抖动；
- 进出门时 WiFi 与蜂窝来回切。

计时期间条件反转就清零重来。

### 4.3 默认开启

设置里默认开。车载热点、随身 WiFi 是唯一真反例：手机全程连着它，那就全程不记。
所以必须给开关，且设置描述里写明这个代价。

## 5. 实现结构

```
NetworkWatcher.snapshots()     一个 NetworkCallback，发 NetworkSnapshot(transport, wifi)
        │
        ├── .map { transport } → NetworkProbe（原有探针逻辑）
        └── .map { wifi }      → ParkingPolicy → RecordingService（停放 / 恢复）
```

- `ParkingPolicy`（纯逻辑，单测覆盖）：只回答「现在该进停放、该退出，还是什么都不做」。
- `RecordingService`：把动作落到订阅、传感器、看门狗、通知与诊断日志上。
- `SamplingLoop.suspendUpdates()` / `resumeUpdates()`：`interval` 置 0 时 `flatMapLatest`
  切到 `emptyFlow()`，上游 `callbackFlow` 的 `awaitClose` 随之移除 listener。

### 5.1 进入停放

```text
if (state != RECORDING) return
setParked(true)
samplingLoop.suspendUpdates() // 注销定位订阅
motionJob.cancel()            // awaitClose → cancelTriggerSensor
watchdog.stop()               // 不误报「很久没有新定位」
tempo.forceStill()            // tier=STILL，清 stillSince（见 6.2）
recorder.flush()              // 最多 20 个点在内存里
通知「已连 WiFi · 暂停采样中」
诊断日志 parking
```

### 5.2 解除停放

```text
setParked(false)
currentIssue() 非 null → 设 locationIssue、提示重试，不恢复订阅
tempo.watch(now)              // SLEEP → STILL，开 15 分钟守候窗口
probeNow()                    // 先探一次，见 6.1
samplingLoop.resumeUpdates()  // 用探针结果后的档位
startMotionWake()
watchdog = newWatchdog().also { it.start() }
通知「开始记录」
诊断日志 parking
```

顺序不能反：先 `resumeUpdates()` 会让订阅立刻回调一个点，探针再请求一个，两路并发；
而且探针的 `onSettled()` 里 `refresh()` 在悬挂状态下无效。

## 6. 必须遵守的约束

### 6.1 退出停放要主动探针

`NetworkProbe` 自己在网络切换后 60 秒探一次。但那时停车刚满 60 秒、还没解除，
探针会被 `parked` 判据挡掉；等解除后它不会再来。不主动调用 `probeNow()`，
出门后就不会 `wake()`，只能按静止档 10 分钟一点。

`probeNow()` 跳过 settle 与冷却（停放已经保证 60 秒稳定），只保留
`Mutex` 防止与事件触发的探针并发。

停放中**到达**的网络事件必须在 `delay(settleMs)` **之前**就判 `parked()` 并忽略：
只在 delay 之后再判的话，退出停放把 `parked` 置回 `false` 之后，同一个断开事件
会和 `probeNow()` 各探一次（0.16.0 实测的双重探针，一次断开两次定位）。

### 6.2 停放要重置「连续静止」

`SamplingTempo.stillSinceMs` 记的是上一个被接受的静止点的时间。停放 8 小时后它
还是 8 小时前，恢复后第一个点算出的静止时长就是 8 小时，直接够 `SLEEP_AFTER_MS`，
于是「离开 WiFi 后只采一个点就睡一小时」。

所以 `forceStill()` 必须清 `stillSinceMs`。**只清它还不够**：恢复后第一个点的
`previous` 仍是停放前的点，静止时长会继续从那里算。因此还要挂一个一次性的
`pendingStillRestart`，让恢复后的第一个点以自己的时间戳作为「开始静止」的时刻。

这与 `watch()` 的「窗口不重置静止计时」是两回事：WiFi 切换不等于出门，
而停放是真正的记录中断。

### 6.3 在途采样点不能覆盖停放状态

`samplingLoop.suspendUpdates()` 之后 `flatMapLatest` 的取消是异步的，可能还有点在队列里。
`RecordingService.onFix` 第一行必须是 `if (parked) return`——要放在
`FixProcessor.onFix` **之前**，否则点已经入库、档位已经更新。

### 6.4 探针与停放不能同时跑

从蜂窝切到 WiFi 后第 60 秒，探针和停放同时到点，而 `forceStill()` 刚好让探针的
「只在静止/休眠档才探」条件成立。结果：刚进停放就 `requestOnce`（最多 20 秒 GPS），
`onSettled()` 还会把通知改回「已记录 N 分钟」。

`NetworkProbe` 必须检查两次：`collect` 里一次（省掉后续动作），`probe()` 开头一次
（挡住 `delay(60s)` 期间进入停放）。

### 6.5 暂停 / 停止要清 parked

`RecordingStateHolder.update()` 在非 `RECORDING` 时会清 `parked`，但
`pauseRecording()` 与 `setParked(true)` 没有先后保证。两处都要显式 `setParked(false)`；
`observeParking` 的采集器入口也要先判 `state == RECORDING`。

### 6.6 停放不改记录意图

`recordingIntent`（开机提醒用）保持 `true`。停放不是用户停止记录，开机时仍应提示
「继续记录」。

### 6.7 停放要清掉「定位失败」

`setParked(true)` 会一并清 `locationIssue`。停放不需要定位，而权限问题如果留着，
会让今日页显示「定位失败 · 点击重试」、通知栏却写着「已连 WiFi」，两条互相矛盾。
恢复采样时 `exitParking` 会重新检测，那才是该报的时机。

同理，清 `locationIssue` 只在**进入停放**时做；`setParked(false)` 不能清，否则
`exitParking` 就丢掉了要不要恢复订阅的依据。

### 6.8 稳定期必须由调用方等出来

`ParkingPolicy.observe()` 只记录当前值并开始计时，**不会自己翻转**；翻转在
`settle()`。`observeParking` 必须 `delay(ParkingPolicy.SETTLE_MS)` 之后再调
`settle()`。

这不是设计洁癖：快照流上 WiFi 状态从 `false` 变 `true` 只会发**一次**事件。
如果指望下一次事件再把 `observe()` 调一遍来确认，停放永远不会发生——0.14.0 就是
这么带着一个完全不生效的开关发出去的（0.14.1 修复）。`collectLatest` 负责在
稳定期内又发生变化时取消当前等待、重新计时。

### 6.9 停放区间是停留与地点的证据

停放期间不采 `track_point`，`StayDetector` 就拿不到点，地点也不会被记录——
跨天停放时两天各只有一个点，谁也成不了停留（0.15.0 的真实问题：晚上回家连
WiFi，第二天出门，这个地点不会出现）。

现在 `RecordingService` 在**进入停放**时记下开始时间与当时的最后位置，在
**退出 / 暂停 / 停止**时把区间按本地日界拆开写进 `track_day.parking_spans`
（JSON，只加列不新建表，`BackupManifest.TABLES` 不动）。`recomputeDay` 把当天的
停放区间转成两个同坐标的证据点（起止各一）一起交给 `StayDetector`，后续的地点
归并、常去地点、到访城市、行程自动生效。

- **不写 `track_point`**：轨迹、点数、里程、回放、导出轨迹都不受影响。
- **位置用进入停放时的最后位置**，停放时不额外请求定位。
- **一直不退出就到退出时再补**：连续几天连着 WiFi 的话，期间不看停留，退出时
  按天拆开并重算那几天。
- 进程被杀会丢掉当前这段区间（重启后重新判定会开始新的一段）。
- `recomputeDay` 的 `dayDao.upsert` 必须原样保留 `parking_spans`，否则每次落点后的
  重算都会把当天的证据清空。

## 7. 对数据与界面的影响

- **不采点**。停放期间不写 `track_point`；`track_day` 的汇总仍按真实点算，
  只多存停放区间（不进点数与里程）。
- **「已记录 N 分钟」不含停放时间**。`DayAggregator` 对超过 10 分钟的间隔不计入
  `moving/stopped`，所以通知与今日页的数字在停放时冻结。
- **停留与地点靠停放区间识别**（见 6.9）。「在家 8 小时」会形成一段覆盖停放时间的
  停留并归到地点，即使当天一个采样点都没有；一天里既没有点也没有停放（没在记录）
  才没有停留。
- **统计页叫「无轨迹」**。判据仍是 `pointCount > 0`，只描述「那天没有任何采样点」，
  不猜原因（没出门 / 没在记录 / 当天还没结束）。一期不区分「停放」与「未记录」：
  两者在数据库里形状相同，要区分得单独记一张停放区间表，而 `BackupManifest.TABLES`
  是精确白名单，加表会让用户手里的旧备份被判不完整。留给二期。
- **地图圆点停在最后采到的位置**。停放时不额外请求定位；要更新位置就点
  「回到当前位置」。这不是缺陷，是省电目标本身。
- **状态必须可见**。通知与今日页胶囊显示「已连 WiFi」，今日页提示条写清
  「断开 WiFi 后自动继续」。不显示的话，用户看着点数不涨会以为记录断了
  （与 `AGENTS.md` §4.11 / §4.30 同一个教训）。

## 8. 已知局限

- WiFi 覆盖到楼下或地库：出门走到断开的那几百米不记；再加上 60 秒稳定期，
  漏点窗口是「覆盖半径 + 60 秒」。
- 车载热点、随身 WiFi：全程连着 = 全程不记，靠设置开关兜底。
- 个别 ROM 在深度省电时可能漏掉 `onLost`，一整天不停放。没有加「停放超时」——
  那会破坏「在家一整天不记录」的语义。兜底是状态可见 + 服务重启后重新求值。
- 整天在家不产生任何点：停留与地点会通过停放区间记录，但 `track_day.pointCount`
  仍是 0，统计页仍叫「无轨迹」，历史页按 `point_count > 0` 过滤、不出现这一天。
- 停放区间只在退出 / 暂停 / 停止时写入；进程被杀会丢掉当前这段。

## 9. 验收

1. 连 WiFi 开始记录 → 60 秒内通知与胶囊变「已连 WiFi」，点数不再增长
2. 覆盖内走动 10 分钟 → 无新点、诊断日志无 `motion` 事件
3. 断 WiFi → 60 秒内恢复；探针落点在家 → 守候窗口，不在家 → 移动档
4. 断 20 秒又连（电梯）→ 不停放、不恢复
5. 停放中改采样档位 → 仍为停放，订阅不恢复
6. 停放中发推送 → 位置是新取的
7. 设置关开关 → 立即恢复
8. 停放 8 小时后 `dumpsys batterystats` 的 gps 时间为 0
9. 服务被杀重启（`START_STICKY`）→ 仍在 WiFi 里则再次停放
10. 统计页灰柱图例显示「当天无轨迹」
