# 压测

JMeter 5.6.3，装在本机 `C:\tools\apache-jmeter-5.6.3`。

## 用法

```
run.bat [host] [port] [threads] [duration]
```

默认 `127.0.0.1 8099 20 30`。

| 目标 | 命令 |
|---|---|
| 本机后端 | `run.bat` |
| VMware NAT 访问宿主机 | `run.bat 192.168.88.1 8099 50 60` |
| 桥接网络 | `run.bat 192.168.0.101 8099 50 60` |
| Docker 容器 | `run.bat 127.0.0.1 8098 50 60` |

跑完看 `report\index.html`，里面是 TPS、响应时间分位、错误率。

## 压测内容

前置线程组执行一次登录拿 JWT，写入全局属性 `payToken`，之后所有下单线程复用。

下单线程组按固定时长循环打 `POST /api/payments`，每单：

- `Idempotency-Key` 用 `${__UUID()}`，保证不吃幂等回放
- `orderNo` 用 `LOAD-${__UUID()}`
- 断言 `$.code == 200`

可调参数：`-JmerchantNo`、`-Jcurrency`、`-JamountMinor`、`-Jusername`、`-Jpassword`。

## 注意

下单是写链路，每单会落 intent、attempt、账本分录、outbox。50 并发跑 60 秒大约是六万单，跑之前先想好清理。造出来的单 `orderNo` 统一以 `LOAD-` 开头，便于定位。

压测时不要开 JMeter 的图形界面，必须走 `-n` 命令行模式。