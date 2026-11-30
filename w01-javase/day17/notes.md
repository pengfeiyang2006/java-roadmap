# day17 笔记：Servlet 全链路 + 并发陷阱

日期：2026-11-30

---

## 一、默认知识（标准定义，可直接背）

1. **Servlet**：运行在服务端的 Java 小程序，职责是接收 HTTP 请求 → 处理业务 → 返回响应。由 Servlet 容器创建和调用，程序员不写 `new`。
2. **Servlet 容器**：Tomcat。负责监听端口、接收请求、分配线程、按 URL 找到对应 Servlet、调用入口方法、把结果写回浏览器。
3. **静态资源**：`.html`、图片、CSS 这类文件不需要业务计算，由 Tomcat 内置的 `DefaultServlet` 直接读磁盘原样返回，不经过你自己写的 Servlet。
4. **生命周期**：默认情况下一次请求到达时才创建实例（可用 `loadOnStartup=1` 改为启动即创建），之后实例长期存活；每个请求由一个独立线程调用 `doGet` / `doPost`。
5. **入口方法**：`doGet`/`doPost` 是框架约定的「每请求调用一次」的方法，`HttpServletRequest`、`HttpServletResponse` 由容器注入。`main` 是 JVM 进程入口，只在启动时执行一次，无法承担「反复调用 + 每次不同参数」。
6. **JDBC Connection 不是线程安全的**：多个线程同时对同一个 Connection 发 SQL，语句与结果集会互相错配。
7. **事务**：把若干条 SQL 绑定为一个整体，全部生效或全部不生效。MySQL 默认每条 SQL 自动提交，需 `setAutoCommit(false)` → 执行 SQL → `commit()` 或 `rollback()`。
8. **连接数量**：MySQL `max_connections` 默认 151，服务端可同时接受多个连接。生产环境用连接池（HikariCP 等）复用连接，但仍是「一个请求借一个连接」，不是所有请求共用同一个连接。

---

## 二、对我问题的白话解读（按提问顺序）

### Q1. Tomcat 为什么「有类」

Tomcat 本身就是 Java 程序，`lib\` 下有 `catalina.jar`、`servlet-api.jar`，靠 `java` 命令启动，读 class 是它的基本能力。

我写的 Servlet 编译成 `.class` 后放进 `WEB-INF/classes`（依赖 jar 放 `WEB-INF/lib`），这是容器规定的位置。Tomcat 用自己的 WebappClassLoader 去读这两个目录，读到带 `@WebServlet` 的类就建立「URL → 类」映射。

**一句话**：不是 Tomcat 天生带我的类，是我把类按它的规矩放进了它指定的目录。

### Q2. servlet 为什么是这几个字母

`serv`（取 server 之意）+ `-let`（表示「小东西」的后缀）。`-let` 的用法来自 `applet` = application + let，早期指浏览器端小程序；`servlet` 与之对称，指服务端小程序。

拼写固定为 `s-e-r-v-e-t`，无其他含义。

### Q3. 服务端小程序是干嘛的

接请求、干活、回结果，三件事：
- 接请求：读 URL 参数、表单数据；
- 干活：查库、计算、判断；
- 回结果：把 HTML / JSON / 文件写回浏览器。

只有「需要按请求内容当场算出结果」时才需要 Servlet；固定的 `.html` 由容器直接返回。

### Q4. 「当场算出来」是什么样

同一个 URL，参数不同，输出不同。`/device?id=2` 只返回 id=2 的那一行，`/device?id=1` 返回另一行；同一个类，靠 `req.getParameter("id")` 取参数再查库。静态文件做不到这一点。

### Q5. 挑数据怎么实现

真正挑数据的是数据库，Java 只负责传条件和读结果：
1. 浏览器请求带参数；
2. `req.getParameter("id")` 得到字符串，转成 `long`；
3. SQL 写成 `WHERE id = ?`，用 `ps.setLong(1, id)` 传值（不拼字符串）；
4. `executeQuery()` 返回 ResultSet，循环取出。

主键有索引时数据库直接定位，无索引则全表逐行比较。

### Q6. `while (rs.next())` 是什么

ResultSet 不能像数组那样用下标取值，它自带当前位置指针，初始在第一行之前。

`next()` = 指针往下挪一格：挪到有数据的行返回 `true`，挪过最后一行返回 `false`。所以 `while (rs.next())` 就是「一直挪到没有数据为止」。

每挪一次，用 `rs.getLong("id")`、`rs.getString("name")` 读当前行的列值，`append` 拼成 `<tr>…</tr>`。三行数据跑三次，页面出三行。

### Q7. Connection 写成成员变量，为什么多个请求会互相干扰

Servlet 实例只有一个，成员变量也只有一份，所有请求线程都在操作同一个 Connection。三种后果：

- **连接被提前关闭**：A 请求 `close()` 后，B 手里的还是同一对象，再执行 SQL 抛 `No operations allowed after connection closed`；
- **事务串用**：一处 `commit`/`rollback` 会连同别的请求的数据一起提交或撤销；
- **驱动状态被扰乱**：两个线程同时往同一 Connection 发 SQL，返回的结果集可能互串。

表现为偶发报错、偶发数据错误，最难排查。

### Q8. 什么是事务

一组 SQL 绑成整体，全成功或全回滚。典型例子：写维修工单的同时扣掉 1 个备件库存，两步必须一起成立。

用法：`setAutoCommit(false)` → 执行 SQL → 全成功 `commit()`，任一步异常 `rollback()`。回滚后数据库回到第一条 SQL 执行之前的状态。

管的是**一致性**。

### Q9. 「串用」是什么意思

两个请求本该各自独立，却因共用同一个 Connection 被算进同一个事务。A 开了事务还没提交，B 的 SQL 通过同一连接执行，也被记进 A 的事务；A 回滚时 B 的数据一起消失。反过来，B 的脏数据也会被 A 的 `commit` 带进库里。

根源仍是成员变量那一份 Connection。

### Q10. 不能有多个 Connection 吗

能，多个连接是正常做法。区别在变量位置：

- 成员变量 → 跟着实例走，实例只有一个，所以只有一份；
- 局部变量 → 每次调用 `doGet` 新建一个，用完 `close`，100 个请求就是 100 个独立连接。

不是「不能有多个」，是「成员变量这个位置只能放一个」。

### Q11. 能不能把 Connection 写成成员变量

语法上能，也跑得起来，但不安全。判断标准一条：这个对象会不会被多个线程同时访问。

- 会 → 不能（Servlet 就是这种）；
- 不会 → 可以（单线程 `main`、命令行工具）。

如果确实想在成员变量上放数据库资源，正确做法是放一个 `DataSource` / 连接池（线程安全），每个请求从池里借 Connection，用完归还。成员变量放的是「池」，不是「那一个连接」。

### Q12. 「被多个线程同时访问」是什么意思

同一时刻两个以上请求在执行同一个对象的代码，并且都在读写它的成员变量。

Tomcat 维护线程池，一个请求派一个线程：线程 T1 在跑 `doGet`，几毫秒后 T2 也在跑同一个实例的 `doGet`，如果 `conn` 是成员变量，两人拿的就是同一个对象。T1 还没 `close`，T2 已经在往它上面发 SQL。

「同时」指两个请求处理过程**时间重叠**，不是严格同一纳秒。单线程时永远排队，不会出现这种情况。

---

## 三、落到代码上的三条硬规则

1. `Connection` 在方法内部获取，`try-with-resources` 里关闭，一个请求一个连接。
2. SQL 条件一律用 `?` 占位，`setXxx` 传值，不拼字符串。
3. 需要多条 SQL 一起成立时，才开事务：`setAutoCommit(false)` → `commit` / `rollback`，且必须在同一个请求、同一个 Connection 内完成。
