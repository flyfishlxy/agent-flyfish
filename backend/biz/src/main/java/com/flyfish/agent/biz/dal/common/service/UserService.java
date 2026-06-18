package com.flyfish.agent.biz.dal.common.service;

import com.flyfish.agent.biz.dal.common.mapper.UserMapper;
import com.flyfish.agent.biz.dal.common.model.dto.UserDTO;
import com.flyfish.agent.biz.dal.common.model.po.UserPO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 用户服务：登录、注册、查询
 * <p>
 * 对外返回 UserDTO，不暴露 password 等敏感字段。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserMapper userMapper;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Value("${agentflyfish.admin.default-password:admin123}")
    private String defaultAdminPassword;

    /**
     * 用户登录
     *
     * @param userId   登录账号
     * @param password 密码（明文）
     * @return 用户信息 DTO（不含密码）
     * @throws IllegalArgumentException 账号不存在或密码错误
     */
    public UserDTO login(String userId, String password) {
        UserPO user = userMapper.selectByUserId(userId);
        if (user == null) {
            throw new IllegalArgumentException("账号不存在");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new IllegalArgumentException("账号已停用");
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new IllegalArgumentException("密码错误");
        }
        // 更新最后登录时间
        String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        userMapper.updateLastLoginAt(user.getId(), now);
        return toUserDTO(user);
    }

    /**
     * 用户注册
     *
     * @param userId   登录账号
     * @param userName 用户姓名
     * @param password 密码（明文）
     * @return 新用户信息 DTO（不含密码）
     * @throws IllegalArgumentException 账号已存在
     */
    public UserDTO register(String userId, String userName, String password) {
        UserPO existing = userMapper.selectByUserId(userId);
        if (existing != null) {
            throw new IllegalArgumentException("账号已存在");
        }

        LocalDateTime now = LocalDateTime.now();
        UserPO user = new UserPO();
        user.setId(generateUlid());
        user.setUserId(userId);
        user.setUserName(userName);
        user.setPassword(passwordEncoder.encode(password));
        user.setLoginId(userId);
        user.setRoleCode("leader");
        user.setOrgName("默认机构");
        user.setStatus(1);
        user.setLastLoginAt(now);
        user.setGmtCreated(now);
        user.setGmtModified(now);
        user.setGmtDeleted(LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        user.setIsDeleted(0);

        userMapper.insert(user);
        log.info("User registered: userId={}, userName={}", userId, userName);
        return toUserDTO(user);
    }

    /**
     * 根据 userId 查询用户（返回 DTO）
     */
    public UserDTO getByUserId(String userId) {
        UserPO po = userMapper.selectByUserId(userId);
        return po != null ? toUserDTO(po) : null;
    }

    /**
     * 初始化默认管理员账号（应用启动时调用）
     */
    public void initDefaultAdmin() {
        UserPO existing = userMapper.selectByUserId("admin");
        if (existing != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        UserPO admin = new UserPO();
        admin.setId(generateUlid());
        admin.setUserId("admin");
        admin.setUserName("管理员");
        admin.setPassword(passwordEncoder.encode(defaultAdminPassword));
        admin.setLoginId("admin");
        admin.setRoleCode("leader");
        admin.setOrgName("默认机构");
        admin.setStatus(1);
        admin.setLastLoginAt(now);
        admin.setGmtCreated(now);
        admin.setGmtModified(now);
        admin.setGmtDeleted(LocalDateTime.of(9999, 12, 31, 23, 59, 59));
        admin.setIsDeleted(0);

        userMapper.insert(admin);
        log.info("Default admin account initialized: admin/******");
    }

    private UserDTO toUserDTO(UserPO po) {
        UserDTO dto = new UserDTO();
        dto.setId(po.getId());
        dto.setUserId(po.getUserId());
        dto.setUserName(po.getUserName());
        dto.setLoginId(po.getLoginId());
        dto.setRoleCode(po.getRoleCode());
        dto.setOrgName(po.getOrgName());
        dto.setStatus(po.getStatus());
        dto.setLastLoginAt(po.getLastLoginAt());
        dto.setGmtCreated(po.getGmtCreated());
        return dto;
    }

    private Long generateUlid() {
        long timestamp = System.currentTimeMillis();
        long random = (long) (Math.random() * 10000);
        return timestamp * 10000 + random;
    }
}
