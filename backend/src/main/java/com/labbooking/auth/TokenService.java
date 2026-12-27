package com.labbooking.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TokenService {
    private final ConcurrentHashMap<String, Session> sessions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final long ttlMillis;

    public TokenService(@Value("${lab.auth.token-ttl-seconds:28800}") long ttlSeconds) {
        this.ttlMillis = ttlSeconds * 1000L;
    }

    public String issue(long userId) {
        byte[] buf = new byte[32];
        random.nextBytes(buf);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        sessions.put(token, new Session(userId, System.currentTimeMillis() + ttlMillis));
        return token;
    }

    public Long resolve(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Session s = sessions.get(token);
        if (s == null) {
            return null;
        }
        if (s.expireAt < System.currentTimeMillis()) {
            sessions.remove(token);
            return null;
        }
        return s.userId;
    }

    public void invalidate(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public void invalidateUser(long userId) {
        Iterator<Map.Entry<String, Session>> it = sessions.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Session> e = it.next();
            if (e.getValue().userId == userId) {
                it.remove();
            }
        }
    }

    public long ttlSeconds() {
        return ttlMillis / 1000L;
    }

    private static final class Session {
        final long userId;
        final long expireAt;
        Session(long userId, long expireAt) {
            this.userId = userId;
            this.expireAt = expireAt;
        }
    }
}
