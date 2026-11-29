package com.trade.user_service.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.trade.user_service.dto.AuthResponse;
import com.trade.user_service.dto.LoginRequest;
import com.trade.user_service.dto.RegisterRequest;
import com.trade.user_service.dto.UserResponse;
import com.trade.user_service.entity.User;
import com.trade.user_service.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserService {

	private final UserRepository userRepository;

	private final PasswordEncoder passwordencoder;

	private final JwtService jwtService;

	private final KafkaTemplate<String, Object> kafkaTemplate;

	private static final String USER_REGISTERED_TOPIC = "user.registered";

//	REGISTER ROUTE LOGIC
	public AuthResponse register(RegisterRequest request) {
		log.info("Registering User :{}" + request.getEmail());

		if (userRepository.existByEmail(request.getEmail())) {
			throw new RuntimeException("Email already Registered !!!" + request.getEmail());
		}
		User user = new User();
		user.setFirstName(request.getFirstName());
		user.setLastName(request.getLastName());
		user.setEmail(request.getEmail());
		user.setPassword(passwordencoder.encode(request.getPassword()));
		user.setWalletBalance(request.getInitialDeposit() != null ? request.getInitialDeposit() : BigDecimal.valueOf(10000));

		User userSaved = userRepository.save(user);

		log.info("User Registered :{}" + request.getEmail());

		// Putting data into Kafka Topic
		Map<String, Object> userRegisteredEvent = new HashMap<>();

		userRegisteredEvent.put("userId", userSaved.getId());
		userRegisteredEvent.put("firstName", userSaved.getFirstName());
		userRegisteredEvent.put("lastName", userSaved.getLastName());
		userRegisteredEvent.put("email", userSaved.getEmail());
		userRegisteredEvent.put("walletBalance", userSaved.getWalletBalance());

		kafkaTemplate.send(USER_REGISTERED_TOPIC, userSaved.getId(), userRegisteredEvent);

		String token = jwtService.generateAccessToken(userSaved.getId(), userSaved.getEmail());

		String refreshToken = jwtService.generateRefreshToken(userSaved.getId());

		return buildAuthResponse(userSaved, token, refreshToken);
	}
	
//	LOGIN ROUTE LOGIC
	public AuthResponse login(LoginRequest request) {
		log.info("Login attemp : {}", request.getEmail());
		
		User user = userRepository.findByEmail(request.getEmail()).orElseThrow(() -> new RuntimeException("User Not Found :" +request.getEmail()));
		
		if(!passwordencoder.matches(request.getPassword(), user.getPassword())) {
			throw new RuntimeException("Invalid Credentials");
		}
		log.info("Login Successfull:{}", user.getId());
		
		String token = jwtService.generateAccessToken(user.getId(), user.getEmail());

		String refreshToken = jwtService.generateRefreshToken(user.getId());

		return buildAuthResponse(user, token, refreshToken);
	}
	
	public UserResponse getUserById(String userId) {
		User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User Not Found: {}" +userId));
		
		return mapToResponse(user);
	}
	
	public UserResponse addFunds(String userId, BigDecimal amount) {
		User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User Not Found: {}" +userId));
		user.setWalletBalance(user.getWalletBalance().add(amount));
		User usersaved = userRepository.save(user);
		
		log.info("Funds {} added to user :{}", amount, userId);
		return mapToResponse(user);
		
	}
	
	public UserResponse deductFunds(String userId, BigDecimal amount) {
		User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User Not Found: {}" +userId));
		if(user.getWalletBalance().compareTo(amount) < 0) {
			throw new RuntimeException("Insufficient Wallet Balance!!!");
		}
		user.setWalletBalance(user.getWalletBalance().subtract(amount));
		User usersaved = userRepository.save(user);
		
		log.info("Funds {} deducted from user :{}", amount, userId);
		return mapToResponse(user);
		
	}
	
	public UserResponse creditFunds(String userId, BigDecimal amount) {
		User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User Not Found: {}" +userId));
		if(user.getWalletBalance().compareTo(amount) < 0) {
			throw new RuntimeException("Insufficient Wallet Balance!!!");
		}
		user.setWalletBalance(user.getWalletBalance().add(amount));
		User usersaved = userRepository.save(user);
		
		log.info("Funds {} credited to user :{}", amount, userId);
		return mapToResponse(user);
		
	}

	/*
	 * HELPER FUNCTIONS
	*/
	private UserResponse mapToResponse(User user) {
		UserResponse response = new UserResponse();
		response.setId(user.getId());
		response.setEmail(user.getEmail());
		response.setFirstName(user.getFirstName());
		response.setLastName(user.getLastName());
		response.setWalletBalance(user.getWalletBalance());
		response.setUserStatus(user.getUserStatus());
		response.setCreatedAt(user.getCreatedAt());
		
		return response;
	}

	private AuthResponse buildAuthResponse(User user, String token, String refreshToken) {
		return new AuthResponse(user.getId(), user.getEmail(), token, refreshToken);
	}
}