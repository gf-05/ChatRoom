package com.example.chat.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.example.chat.common.BusinessException;
import com.example.chat.common.IdGenerator;
import com.example.chat.config.DriveProperties;
import com.example.chat.dto.ProfileForm;
import com.example.chat.dto.RegisterForm;
import com.example.chat.dto.UserView;
import com.example.chat.entity.Friendship;
import com.example.chat.entity.RequestStatus;
import com.example.chat.entity.User;
import com.example.chat.entity.UserRole;
import com.example.chat.entity.UserStatus;
import com.example.chat.repository.FriendRequestRepository;
import com.example.chat.repository.FriendshipRepository;
import com.example.chat.repository.UserRepository;

/**
 * 用户管理模块 Service（设计文档 2.2 用户管理模块、2.4 用户注册登录、4.1.1 users 集合）。
 *
 * <p>职责：注册、登录校验、资料修改、用户搜索、公开资料视图组装。
 * 用户名唯一性由 uk_users_username 唯一索引兜底，避免并发注册产生重复账号。</p>
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;
    private final FriendRequestRepository friendRequestRepository;
    private final PasswordEncoder passwordEncoder;
    private final IdGenerator idGenerator;
    private final ChatStateFacade chatStateFacade;
    private final DriveProperties driveProperties;

    public UserService(UserRepository userRepository,
                       FriendshipRepository friendshipRepository,
                       FriendRequestRepository friendRequestRepository,
                       PasswordEncoder passwordEncoder,
                       IdGenerator idGenerator,
                       ChatStateFacade chatStateFacade,
                       DriveProperties driveProperties) {
        this.userRepository = userRepository;
        this.friendshipRepository = friendshipRepository;
        this.friendRequestRepository = friendRequestRepository;
        this.passwordEncoder = passwordEncoder;
        this.idGenerator = idGenerator;
        this.chatStateFacade = chatStateFacade;
        this.driveProperties = driveProperties;
    }

    /**
     * 注册用户：检查用户名唯一性 → BCrypt 哈希密码 → 写入 users 集合。
     */
    public User register(RegisterForm form) {
        if (!form.getPassword().equals(form.getConfirmPassword())) {
            throw new BusinessException("两次输入的密码不一致");
        }
        if (userRepository.existsByUsername(form.getUsername())) {
            throw new BusinessException("用户名已存在，请更换后重试");
        }

        Instant now = Instant.now();
        User user = new User();
        user.setId(idGenerator.nextUserId());
        user.setUsername(form.getUsername().trim());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setNickname(form.getNickname().trim());
        user.setAvatar("/images/default.png");
        user.setSignature("这个人很懒，还没有留下签名");
        user.setStatus(UserStatus.NORMAL);
        user.setRole(UserRole.USER);
        user.setCreateTime(now);
        user.setUpdateTime(now);
        user.setUsedBytes(0L);
        user.setQuotaBytes(driveProperties.getQuotaBytes());

        try {
            User saved = userRepository.save(user);
            chatStateFacade.cacheUserProfile(saved.getId(), saved.getUsername(), saved.getNickname(),
                    saved.getAvatar(), saved.getSignature());
            log.info("新用户注册成功: {} ({})", saved.getUsername(), saved.getId());
            return saved;
        } catch (DuplicateKeyException ex) {
            // 并发注册时由唯一索引兜底
            throw new BusinessException("用户名已存在，请更换后重试");
        }
    }

    /**
     * 登录校验：账号存在、未被封禁、密码哈希匹配。
     */
    public User authenticate(String username, String rawPassword) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new BusinessException("用户名或密码错误"));
        if (user.isBanned()) {
            throw new BusinessException("账号已被封禁，请联系管理员");
        }
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new BusinessException("用户名或密码错误");
        }
        return user;
    }

    public Optional<User> findById(String userId) {
        return userRepository.findById(userId);
    }

    public User requireUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("用户不存在"));
    }

    /**
     * 修改个人资料。修改后清除 Redis 资料缓存，下一次查询回源 MongoDB（设计文档 5.1）。
     */
    public User updateProfile(String userId, ProfileForm form) {
        User user = requireUser(userId);
        user.setNickname(form.getNickname().trim());
        user.setSignature(form.getSignature() == null ? "" : form.getSignature().trim());
        if (form.getAvatar() != null && !form.getAvatar().isBlank()) {
            user.setAvatar(form.getAvatar().trim());
        }
        user.setUpdateTime(Instant.now());
        User saved = userRepository.save(user);
        chatStateFacade.evictUserProfile(userId);
        chatStateFacade.cacheUserProfile(saved.getId(), saved.getUsername(), saved.getNickname(),
                saved.getAvatar(), saved.getSignature());
        return saved;
    }

    /**
     * 用户搜索（设计文档 2.2 用户管理模块：用户搜索；好友管理模块：搜索用户）。
     * 结果附带「是否已是好友」「是否已有待处理申请」，便于前端按钮状态。
     */
    public List<UserView> search(String currentUserId, String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return List.of();
        }
        return userRepository
                .findTop20ByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCase(kw, kw)
                .stream()
                .filter(u -> !u.getId().equals(currentUserId))
                .filter(u -> u.getStatus() != UserStatus.BANNED)
                .map(u -> toView(u, currentUserId))
                .toList();
    }

    /**
     * 按用户唯一 ID 精确查找（公共大厅加好友入口）。
     * 用户名/昵称可以重复，ID 不可重复，因此用于从大厅成员中准确找到目标用户。
     */
    public UserView findByExactId(String currentUserId, String targetUserId) {
        String id = targetUserId == null ? "" : targetUserId.trim();
        if (id.isEmpty()) {
            throw new BusinessException("请输入用户 ID");
        }
        if (id.equals(currentUserId)) {
            throw new BusinessException("这是你自己的 ID，无需添加好友");
        }
        User target = userRepository.findById(id)
                .orElseThrow(() -> new BusinessException("未找到该 ID 对应的用户"));
        if (target.getStatus() == UserStatus.BANNED) {
            throw new BusinessException("该账号已被封禁");
        }
        return toView(target, currentUserId);
    }

    /** 组装用户视图，附带在线状态、好友关系与申请状态。 */
    public UserView toView(User user, String currentUserId) {
        UserView view = new UserView();
        view.setId(user.getId());
        view.setUsername(user.getUsername());
        view.setNickname(user.getNickname());
        view.setAvatar(user.getAvatar());
        view.setSignature(user.getSignature());
        view.setRole(user.getRole() == null ? UserRole.USER.name() : user.getRole().name());
        view.setStatus(user.getStatus() == null ? UserStatus.NORMAL.name() : user.getStatus().name());
        view.setOnline(chatStateFacade.isOnline(user.getId()));
        if (currentUserId != null && !currentUserId.equals(user.getId())) {
            boolean friend = friendshipRepository.existsByUserIdAndFriendId(currentUserId, user.getId());
            view.setFriend(friend);
            boolean pending = friendRequestRepository.existsByFromUserIdAndToUserIdAndStatus(
                            currentUserId, user.getId(), RequestStatus.PENDING)
                    || friendRequestRepository.existsByFromUserIdAndToUserIdAndStatus(
                            user.getId(), currentUserId, RequestStatus.PENDING);
            view.setRequestPending(pending);
        }
        return view;
    }

    /**
     * 读取公开资料，优先使用 Redis 缓存 cache:user:{userId}（设计文档 4.2 用户资料缓存）。
     * 缓存未命中时回源 MongoDB 并回填缓存。
     */
    public UserView getPublicProfile(String userId) {
        User user = requireUser(userId);
        UserView view = toView(user, null);
        chatStateFacade.cacheUserProfile(user.getId(), user.getUsername(), user.getNickname(),
                user.getAvatar(), user.getSignature());
        return view;
    }

    /** 好友数量（个人资料页展示）。 */
    public long countFriends(String userId) {
        return friendshipRepository.countByUserId(userId);
    }

    /** 内部方法：判断好友关系，供其他 Service 复用。 */
    boolean isFriend(String userId, String friendId) {
        return friendshipRepository.existsByUserIdAndFriendId(userId, friendId);
    }

    /** 内部方法：建立双向好友关系（幂等）。 */
    void createBidirectionalFriendship(String userA, String userB) {
        Instant now = Instant.now();
        if (!friendshipRepository.existsByUserIdAndFriendId(userA, userB)) {
            friendshipRepository.save(new Friendship(
                    idGenerator.nextFriendshipId(), userA, userB, now));
        }
        if (!friendshipRepository.existsByUserIdAndFriendId(userB, userA)) {
            friendshipRepository.save(new Friendship(
                    idGenerator.nextFriendshipId(), userB, userA, now));
        }
    }
}
