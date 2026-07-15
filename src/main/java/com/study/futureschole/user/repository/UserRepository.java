package com.study.futureschole.user.repository;

import com.study.futureschole.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
}
