# 压测

JMeter 5.6.3，装在 `D:\tool_jmeter\apache-jmeter-5.6.3`。

桌面有两个入口：

- **Apache JMeter**：打开图形界面，空计划
- **ChaiPay 压测计划**：菜单，选一个直接载入对应场景

## 三个测试计划

| 文件 | 压什么 | 写库 |
|---|---|---|
| `readonly.jmx` | GET /api/payments 列表 | 否 |
| `chaipay-payment.jmx` | POST /api/payments 下单 | 是 |
| `mixed.jmx` | 读 30 并发 + 写 20 并发 | 是 |

每个计划都是三层结构：Test Plan 变量 → 前置线程组（登录一次拿 JWT）→ 业务线程组。

## 图形界面怎么用

双击桌面「ChaiPay 压测计划」，输入 1 / 2 / 3，JMeter 打开并载入计划。

界面上：

1. 左侧树展开，能看到「前置：登录取令牌」和业务线程组
2. 点工具栏绿色三角开始，红色方块停
3. 跑完看下方「聚合报告」，有平均、中位、90%、95%、99% 和吞吐量
4. 改并发：点业务线程组，右侧改线程数和时长，不用改脚本

压测时不要在图形界面里跑大数据量，界面本身吃内存。真压用下面的命令行。

## 命令行

```
run.bat                                  默认 127.0.0.1:8099，20 并发 30 秒
run.bat 192.168.88.1 8099 50 60          VMware NAT 打宿主机
run.bat 192.168.0.101 8099 50 60         桥接网络
run.bat 127.0.0.1 8098 50 60             打 Docker 映射端口
```

跑完看 `report\index.html`。

## 参数

`host`、`port`、`username`、`password`、`merchantNo`、`currency`、`threads`、`duration` 都是 Test Plan 用户定义变量，命令行用 `-Jname=value` 覆盖，例如：

```
jmeter -n -t readonly.jmx -Jthreads=100 -Jduration=120 -l r.jtl -e -o report
```

## 注意

下单是写链路，每单落 intent、attempt、账本分录、outbox。造出来的单 `orderNo` 前缀是 `LOAD-`（单场景）或 `MIX-`（混合场景），清理时按前缀找。

压测前确认后端在跑，`http://127.0.0.1:8099` 能通。服务没起的话全是连接被拒。