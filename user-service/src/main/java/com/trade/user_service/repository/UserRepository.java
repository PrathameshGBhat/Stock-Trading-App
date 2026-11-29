package com.trade.user_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.trade.user_service.entity.User;

public interface UserRepository extends JpaRepository<User, String>{

	boolean existByEmail(String emailId);

	Optional<User> findByEmail(String email);

}
 