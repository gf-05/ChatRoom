package com.example.chat.service;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.TimeText;
import com.example.chat.dto.AdminStats;
import com.example.chat.dto.AdminUserView;
import com.example.chat.entity.User;
import com.example.chat.entity.UserStatus;
import com.example.chat.repository.ConversationRepository;
import com.example.chat.repository.MessageQueryRepository;
import com.example.chat.repository.UserRepository;

/**
 * 系统管理模块 Service（设计文档 2.1 系统角色分析、2.2 系统管理模块）。
 *
 * <p>功能保持简单：用户分页查询、封禁/解封、基础统计与数据库/缓存运行状态查看。
 * 不做复杂权限体系，只区分 USER / ADMIN 两种角色，权限校验由 AdminInterceptor 完成。</p>
 */
@Service
public class AdminService {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final UserRepository userRepository;
    private final ConversationRepository conversationRepository;
    private final MessageQueryRepository messageQueryRepository;
    private final MongoTemplate mongoTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final ChatStateFacade chatStateFacade;

    public AdminService(UserRepository userRepository,
                        ConversationRepository conversationRepository,
                        MessageQueryRepository messageQueryRepository,
                        MongoTemplate mongoTemplate,
                        StringRedisTemplate stringRedisTemplate,
                        ChatStateFacade chatStateFacade) {
        this.userRepository = userRepository;
        this.conversationRepository = conversationRepository;
        this.messageQueryRepository = messageQueryRepository;
        this.mongoTemplate = mongoTemplate;
        this.stringRedisTemplate = stringRedisTemplate;
        this.chatStateFacade = chatStateFacade;
    }

    /**
     * 用户分页查询（可按用户名/昵称模糊搜索）。
     */
    public Page<AdminUserView> listUsers(String keyword, int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.DESC, "createTime"));
        String kw = keyword == null ? "" : keyword.trim();
        Page<User> users = kw.isEmpty()
                ? userRepository.findAll(pageRequest)
                : userRepository.findByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCase(kw, kw, pageRequest);
        return users.map(this::toAdminView);
    }

    /**
     * 封禁用户。管理员不能封禁自己，避免把自己锁在系统外。
     */
    public void ban(String adminId, String userId) {
        if (adminId.equals(userId)) {
            throw new BusinessException("不能封禁当前登录的管理员账号");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("用户不存在"));
        user.setStatus(UserStatus.BANNED);
        user.setUpdateTime(java.time.Instant.now());
        userRepository.save(user);
        chatStateFacade.evictUserProfile(userId);
        chatStateFacade.markOffline(userId);
        log.info("管理员 {} 封禁用户 {}", adminId, userId);
    }

    /** 解封用户。 */
    public void unban(String adminId, String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("用户不存在"));
        user.setStatus(UserStatus.NORMAL);
        user.setUpdateTime(java.time.Instant.now());
        userRepository.save(user);
        chatStateFacade.evictUserProfile(userId);
        log.info("管理员 {} 解封用户 {}", adminId, userId);
    }

    /**
     * 基础统计 + 运行状态（设计文档 2.2、7.4：数据库/缓存运行状态查看）。
     */
    public AdminStats stats() {
        AdminStats stats = new AdminStats();
        stats.setTotalUsers(userRepository.count());
        stats.setBannedUsers(userRepository.countByStatus(UserStatus.BANNED));
        stats.setTotalMessages(messageQueryRepository.countAll());
        stats.setTotalConversations(conversationRepository.count());
        stats.setOnlineUsers(countOnlineUsers());
        stats.setMongoStatus(pingMongo());
        stats.setRedisStatus(pingRedis());
        return stats;
    }

    /** 在线用户数：按 online:user:* 键统计（数据量小的课程项目可接受）。 */
    private long countOnlineUsers() {
        try {
            Set<String> keys = stringRedisTemplate.keys("online:user:*");
            return keys == null ? 0L : keys.size();
        } catch (RuntimeException ex) {
            log.debug("统计在线用户失败：{}", ex.getMessage());
            return 0L;
        }
    }

    private String pingMongo() {
        try {
            mongoTemplate.executeCommand("{ ping: 1 }");
            return "UP";
        } catch (RuntimeException ex) {
            return "DOWN";
        }
    }

    private String pingRedis() {
        try {
            String pong = stringRedisTemplate.getConnectionFactory().getConnection().ping();
            return pong == null ? "DOWN" : "UP";
        } catch (RuntimeException ex) {
            return "DOWN";
        }
    }

    private AdminUserView toAdminView(User user) {
        AdminUserView view = new AdminUserView();
        view.setId(user.getId());
        view.setUsername(user.getUsername());
        view.setNickname(user.getNickname());
        view.setStatus(user.getStatus() == null ? UserStatus.NORMAL.name() : user.getStatus().name());
        view.setRole(user.getRole() == null ? "USER" : user.getRole().name());
        view.setCreateTimeText(TimeText.fullText(user.getCreateTime()));
        return view;
    }
}
