package com.fullStack.expenseTracker.services.impls;

import com.fullStack.expenseTracker.dto.reponses.ApiResponseDto;
import com.fullStack.expenseTracker.enums.ApiResponseStatus;
import com.fullStack.expenseTracker.dto.requests.ResetPasswordRequestDto;
import com.fullStack.expenseTracker.dto.requests.SignUpRequestDto;
import com.fullStack.expenseTracker.exceptions.*;
import com.fullStack.expenseTracker.factories.RoleFactory;
import com.fullStack.expenseTracker.models.User;
import com.fullStack.expenseTracker.repository.UserRepository;
import com.fullStack.expenseTracker.services.AuthService;
import com.fullStack.expenseTracker.services.NotificationService;
import com.fullStack.expenseTracker.services.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.Set;
import java.util.UUID;

@Component
@Slf4j
public class AuthServiceImpl implements AuthService {

    @Autowired
    UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    RoleFactory roleFactory;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.verificationCodeExpirationMs}")
    private long EXPIRY_PERIOD;

    @Override
    @Transactional(rollbackFor = UserServiceLogicException.class)
    public ResponseEntity<ApiResponseDto<?>> save(SignUpRequestDto signUpRequestDto)
            throws UserAlreadyExistsException, UserServiceLogicException {
        User existing = userRepository.findByEmail(signUpRequestDto.getEmail()).orElse(null);
        boolean pendingRetry = existing != null && !existing.isEnabled()
                && existing.getVerificationCode() != null
                && existing.getUsername().equalsIgnoreCase(signUpRequestDto.getUserName())
                && passwordEncoder.matches(signUpRequestDto.getPassword(), existing.getPassword());

        if (!pendingRetry && userService.existsByUsername(signUpRequestDto.getUserName())) {
            throw new UserAlreadyExistsException("Registration Failed: username is already taken!");
        }
        if (!pendingRetry && existing != null) {
            throw new UserAlreadyExistsException("Registration Failed: email is already taken!");
        }

        try {
            User user = pendingRetry ? existing : createUser(signUpRequestDto);
            if (pendingRetry) {
                user.setVerificationCode(generateVerificationCode());
                user.setVerificationCodeExpiryTime(calculateCodeExpirationTime());
            }
            userRepository.saveAndFlush(user);
            notificationService.sendUserRegistrationVerificationEmail(user);

            return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponseDto<>(
                    ApiResponseStatus.SUCCESS, HttpStatus.CREATED,"Verification email has been successfully sent!"
            ));

        }catch(Exception e) {
            log.error("Registration failed: {}", e.getMessage());
            throw new UserServiceLogicException("Registration failed: Something went wrong!");
        }

    }

    @Override
    public ResponseEntity<ApiResponseDto<?>> verifyRegistrationVerification(String code) throws UserVerificationFailedException {
        User user = userRepository.findByVerificationCode(code);

        if (user == null || user.isEnabled()) {
            throw new UserVerificationFailedException("Verification failed: invalid verification code!");
        }

        long currentTimeInMs = System.currentTimeMillis();
        long codeExpiryTimeInMillis = user.getVerificationCodeExpiryTime().getTime();

        if (currentTimeInMs > codeExpiryTimeInMillis) {
            throw new UserVerificationFailedException("Verification failed: expired verification code!");
        }

        user.setVerificationCode(null);
        user.setVerificationCodeExpiryTime(null);
        user.setEnabled(true);
        userRepository.save(user);

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(new ApiResponseDto<>(
                ApiResponseStatus.SUCCESS, HttpStatus.ACCEPTED, "Verification successful: User account has been successfully created!"
        ));
    }

    @Override
    public ResponseEntity<ApiResponseDto<?>> resendVerificationCode(String email) throws UserNotFoundException, UserServiceLogicException {

        User user = userService.findByEmail(email);

        try {
            user.setVerificationCode(generateVerificationCode());
            user.setVerificationCodeExpiryTime(calculateCodeExpirationTime());
            user.setEnabled(false);

            userRepository.save(user);
            notificationService.sendUserRegistrationVerificationEmail(user);

            return ResponseEntity.status(HttpStatus.OK).body(new ApiResponseDto<>(
                    ApiResponseStatus.SUCCESS, HttpStatus.OK, "Verification email has been resent successfully!")
            );
        }catch(Exception e) {
            log.error("Registration verification failed: {}", e.getMessage());
            throw new UserServiceLogicException("Registration failed: Something went wrong!");
        }

    }

    @Override
    @Transactional(rollbackFor = UserServiceLogicException.class)
    public ResponseEntity<ApiResponseDto<?>> verifyEmailAndSendForgotPasswordVerificationEmail(String email)
            throws UserServiceLogicException {
        User user = userRepository.lockByEmail(email).filter(User::isEnabled).orElse(null);
        if (user != null) {
            user.setPasswordResetCode(UUID.randomUUID().toString());
            user.setPasswordResetExpiryTime(new Date(System.currentTimeMillis() + 15 * 60_000L));
            try {
                notificationService.sendForgotPasswordVerificationEmail(user);
            } catch (Exception e) {
                log.error("Could not send password reset email", e);
                throw new UserServiceLogicException("Could not send a password reset email. Try again later.");
            }
        }
        return ResponseEntity.accepted().body(new ApiResponseDto<>(
                ApiResponseStatus.SUCCESS, HttpStatus.ACCEPTED,
                "If an active account exists, a password reset code has been sent."));
    }

    @Override
    public ResponseEntity<ApiResponseDto<?>> verifyForgotPasswordVerification(String email, String code)
            throws UserVerificationFailedException {
        User user = userRepository.findByEmail(email).orElse(null);
        if (!validResetCode(user, code)) {
            throw new UserVerificationFailedException("The reset code is invalid or expired.");
        }
        return ResponseEntity.accepted().body(new ApiResponseDto<>(
                ApiResponseStatus.SUCCESS, HttpStatus.ACCEPTED, "Password reset code verified."));
    }

    @Override
    @Transactional
    public ResponseEntity<ApiResponseDto<?>> resetPassword(ResetPasswordRequestDto request) {
        User user = userRepository.lockByEmail(request.getEmail()).orElse(null);
        if (!validResetCode(user, request.getResetCode())) {
            return passwordError("The reset code is invalid or expired.");
        }
        return updatePassword(user, request.getNewPassword());
    }

    @Override
    @Transactional
    public ResponseEntity<ApiResponseDto<?>> changePassword(ResetPasswordRequestDto request, String email)
            throws UserNotFoundException {
        User user = userRepository.lockByEmail(email).filter(User::isEnabled)
                .orElseThrow(() -> new UserNotFoundException("Active account not found."));
        String currentPassword = request.getCurrentPassword();
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            return passwordError("The current password is incorrect.");
        }
        return updatePassword(user, request.getNewPassword());
    }

    private boolean validResetCode(User user, String code) {
        return user != null && user.isEnabled() && code != null
                && code.equals(user.getPasswordResetCode())
                && user.getPasswordResetExpiryTime() != null
                && user.getPasswordResetExpiryTime().after(new Date());
    }

    private ResponseEntity<ApiResponseDto<?>> passwordError(String message) {
        return ResponseEntity.badRequest().body(new ApiResponseDto<>(
                ApiResponseStatus.FAILED, HttpStatus.BAD_REQUEST, message));
    }

    private ResponseEntity<ApiResponseDto<?>> updatePassword(User user, String newPassword) {
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordResetCode(null);
        user.setPasswordResetExpiryTime(null);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ApiResponseDto<>(
                ApiResponseStatus.SUCCESS, HttpStatus.CREATED, "Password updated."));
    }

    private User createUser(SignUpRequestDto signUpRequestDto) throws RoleNotFoundException {
        return new User(
                signUpRequestDto.getUserName(),
                signUpRequestDto.getEmail(),
                passwordEncoder.encode(signUpRequestDto.getPassword()),
                generateVerificationCode(),
                calculateCodeExpirationTime(),
                false,
                Set.of(roleFactory.getInstance("user"))
        );
    }

    private String generateVerificationCode() {
        return String.valueOf((int) (Math.random() * 1000000));
    }

    private Date calculateCodeExpirationTime() {
        long currentTimeInMs = System.currentTimeMillis();
        return new Date(currentTimeInMs + EXPIRY_PERIOD);
    }

}
