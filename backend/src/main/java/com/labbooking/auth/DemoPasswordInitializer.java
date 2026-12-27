package com.labbooking.auth;

import com.labbooking.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class DemoPasswordInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoPasswordInitializer.class);
    private final UserRepository userRepository;
    private final String demoPassword;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public DemoPasswordInitializer(UserRepository userRepository,
                                   @Value("${lab.demo.password}") String demoPassword) {
        this.userRepository = userRepository;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<Map<String, Object>> rows = userRepository.listDemoPlaceholderUsers();
        if (rows.isEmpty()) {
            log.info("演示账号密码无需初始化");
            return;
        }
        String hash = encoder.encode(demoPassword);
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            userRepository.updatePasswordHash(id, hash);
            log.info("已将演示账号 {} 的占位密码替换为 BCrypt 哈希", row.get("username"));
        }
    }
}
