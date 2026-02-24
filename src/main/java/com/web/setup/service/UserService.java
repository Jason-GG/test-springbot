package com.web.setup.service;

import com.web.setup.entity.User;
import com.web.setup.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private static final String CACHE_PREFIX = "user:";

    private final UserRepository userRepository;
    private final RedisService redisService;
    private final ObjectMapper objectMapper;

    public UserService(UserRepository userRepository,
                       RedisService redisService,
                       ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.redisService = redisService;
        this.objectMapper = objectMapper;
    }

    public User createUser(User user) {
        if (userRepository.existsByEmail(user.getEmail())) {
            throw new RuntimeException("Email already exists: " + user.getEmail());
        }
        User saved = userRepository.save(user);
        redisService.save(CACHE_PREFIX + saved.getId(), saved);
        return saved;
    }

    public User getUserById(Long id) {
        String cacheKey = CACHE_PREFIX + id;

        Object cached = redisService.get(cacheKey);
        if (cached != null) {
            System.out.println(">>> Cache HIT for key: " + cacheKey);
            return objectMapper.convertValue(cached, User.class);
        }

        System.out.println(">>> Cache MISS for key: " + cacheKey + " - querying PostgreSQL");
        User user = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));

        redisService.save(cacheKey, user);
        return user;
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public User updateUser(Long id, User updatedUser) {
        User existing = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id: " + id));

        existing.setName(updatedUser.getName());
        existing.setEmail(updatedUser.getEmail());

        User saved = userRepository.save(existing);
        redisService.delete(CACHE_PREFIX + id);
        redisService.save(CACHE_PREFIX + id, saved);
        return saved;
    }

    public void deleteUser(Long id) {
        if (!userRepository.existsById(id)) {
            throw new RuntimeException("User not found with id: " + id);
        }
        userRepository.deleteById(id);
        redisService.delete(CACHE_PREFIX + id);
        System.out.println(">>> Deleted user " + id + " from DB and cache");
    }
}