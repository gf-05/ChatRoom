package com.example.chat.config;

import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.example.chat.common.IdGenerator;
import com.example.chat.dto.RegisterForm;
import com.example.chat.entity.Friendship;
import com.example.chat.entity.LobbyMessage;
import com.example.chat.entity.User;
import com.example.chat.entity.UserRole;
import com.example.chat.repository.FriendshipRepository;
import com.example.chat.repository.LobbyMessageRepository;
import com.example.chat.repository.UserRepository;
import com.example.chat.service.ChatService;
import com.example.chat.service.UserService;

/**
 * 开发环境演示数据初始化（{@code db/init-chat-system.js} 的 Java 等价实现）。
 *
 * <p>用途：机器上没有安装 MongoDB Shell（mongosh）时，无需执行脚本也能得到一组
 * 可直接登录的演示账号（密码均为 123456）：</p>
 * <ul>
 *   <li>{@code admin} —— 系统管理员，可进入 /admin 管理后台；</li>
 *   <li>{@code zhangsan} / {@code lisi} —— 互为好友，已有一条会话与一条示例消息。</li>
 * </ul>
 *
 * <p><b>默认关闭</b>，只有显式开启才会写入数据，避免污染真实环境：</p>
 * <pre>
 * java -jar target/chat-room-1.0.0.jar --chat.bootstrap.demo-data=true
 * </pre>
 *
 * <p>幂等：已存在 admin 账号时直接跳过。</p>
 */
@Component
@Order(2)
public class DemoDataBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataBootstrap.class);

    private final boolean enabled;
    private final UserService userService;
    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;
    private final LobbyMessageRepository lobbyMessageRepository;
    private final ChatService chatService;
    private final IdGenerator idGenerator;

    public DemoDataBootstrap(@Value("${chat.bootstrap.demo-data:false}") boolean enabled,
                             UserService userService,
                             UserRepository userRepository,
                             FriendshipRepository friendshipRepository,
                             LobbyMessageRepository lobbyMessageRepository,
                             ChatService chatService,
                             IdGenerator idGenerator) {
        this.enabled = enabled;
        this.userService = userService;
        this.userRepository = userRepository;
        this.friendshipRepository = friendshipRepository;
        this.lobbyMessageRepository = lobbyMessageRepository;
        this.chatService = chatService;
        this.idGenerator = idGenerator;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        try {
            seed();
        } catch (Exception ex) {
            log.warn("演示数据初始化失败（不影响应用运行）：{}", ex.getMessage());
        }
    }

    private void seed() {
        Optional<User> existing = userRepository.findByUsername("admin");
        if (existing.isPresent()) {
            log.info("演示数据已存在（admin），跳过初始化");
            return;
        }

        User admin = userService.register(form("admin", "系统管理员"));
        admin.setRole(UserRole.ADMIN);
        userRepository.save(admin);

        User zhangsan = userService.register(form("zhangsan", "张三"));
        User lisi = userService.register(form("lisi", "李四"));

        bindFriends(zhangsan.getId(), lisi.getId());
        chatService.sendTextMessage(zhangsan.getId(), lisi.getId(), "你好，最近怎么样？");

        // v2 公共大厅欢迎消息：首次进入大厅时不至于空白。
        LobbyMessage welcome = new LobbyMessage();
        welcome.setId(idGenerator.next("L"));
        welcome.setSenderId(zhangsan.getId());
        welcome.setSenderUsername(zhangsan.getUsername());
        welcome.setSenderNickname(zhangsan.getNickname());
        welcome.setContent("欢迎来到公共大厅！这里的所有在线用户都能看到你的发言。");
        welcome.setSendTime(Instant.now());
        lobbyMessageRepository.save(welcome);

        log.info("演示数据初始化完成：admin / zhangsan / lisi（密码均为 123456）+ 大厅欢迎消息");
    }

    /** 双向写入好友关系（设计文档 4.1.2：A→B 与 B→A 各一条）。 */
    private void bindFriends(String userA, String userB) {
        Instant now = Instant.now();
        friendshipRepository.save(new Friendship(idGenerator.nextFriendshipId(), userA, userB, now));
        friendshipRepository.save(new Friendship(idGenerator.nextFriendshipId(), userB, userA, now));
    }

    private RegisterForm form(String username, String nickname) {
        RegisterForm form = new RegisterForm();
        form.setUsername(username);
        form.setNickname(nickname);
        form.setPassword("123456");
        form.setConfirmPassword("123456");
        return form;
    }
}
