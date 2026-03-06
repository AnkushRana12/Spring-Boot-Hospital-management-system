package com.codingshuttle.youtube.hospitalManagement.security;

import com.codingshuttle.youtube.hospitalManagement.dto.LoginRequestDto;
import com.codingshuttle.youtube.hospitalManagement.dto.LoginResponseDto;
import com.codingshuttle.youtube.hospitalManagement.dto.SignupRequestDto;
import com.codingshuttle.youtube.hospitalManagement.dto.SignupResponseDto;
import com.codingshuttle.youtube.hospitalManagement.entity.Patient;
import com.codingshuttle.youtube.hospitalManagement.entity.User;
import com.codingshuttle.youtube.hospitalManagement.entity.type.AuthProviderType;
import com.codingshuttle.youtube.hospitalManagement.entity.type.RoleType;
import com.codingshuttle.youtube.hospitalManagement.repository.PatientRepository;
import com.codingshuttle.youtube.hospitalManagement.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final AuthenticationManager authenticationManager;
    private final AuthUtil authUtil;
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final PatientRepository patientRepository;

    public LoginResponseDto login(LoginRequestDto loginRequestDto) {

        Authentication authentication=authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginRequestDto.getUsername(),loginRequestDto.getPassword())
        );
User user= (User) authentication.getPrincipal();

String token=authUtil.genrateAccessToken(user);
return new LoginResponseDto(token, user.getId());
    }

    public  User signUpInternal(SignupRequestDto signupRequestDto,AuthProviderType authProviderType,String providerId){
        User user=userRepository.findByUsername(signupRequestDto.getUsername()).orElse(null);

        if(user !=null)throw new IllegalArgumentException("user already exist");

        user= User.builder()
                .username(signupRequestDto.getUsername())
                .providerId(providerId)
                .providerType(authProviderType)
                .roles(signupRequestDto.getRoles())
                .build();
        if(authProviderType ==AuthProviderType.EMAIL){
            user.setPassword(passwordEncoder.encode(signupRequestDto.getPassword()));
        }

    user=    userRepository.save(user);
        Patient patient=Patient.builder()
                .name(signupRequestDto.getName())
                .email(signupRequestDto.getUsername())
                .user(user)
                .build();

        patientRepository.save(patient);
        return user;
    }



    public SignupResponseDto signup(SignupRequestDto signupRequestDto) {

        User user=signUpInternal(signupRequestDto,AuthProviderType.EMAIL,null);
  return new SignupResponseDto(user.getId(), user.getUsername());
    }

    @Transactional
    public ResponseEntity<LoginResponseDto> handleOuth2LoginRequest(OAuth2User oAuth2User, String registationId) {

        AuthProviderType providerType = authUtil.getProviderTypeFromRegistrationId(registationId);
        String providerId = authUtil.dtermineProviderIdFromAuth2User(oAuth2User, registationId);

        User user = (User) userRepository.findByProviderIdAndProviderType(providerId, providerType).orElse(null);

        String email = oAuth2User.getAttribute("email");

        String name= oAuth2User.getAttribute("name");
        User emailUser = userRepository.findByUsername(email).orElse(null);

        if (user == null && emailUser == null) {
            //sign up flow
            String username = authUtil.detemineUsernameFromOAuth2User(oAuth2User, registationId, providerId);

           user = signUpInternal(new SignupRequestDto(username, null,name,Set.of(RoleType.PATIENT)),providerType,providerId);

        } else if (user != null) {
            if (email != null && !email.isBlank() && !email.equals(user.getUsername())) {

                user.setUsername(email);
                userRepository.save(user);
            }
        }else{

            throw new BadCredentialsException("this email is already register with provider"+emailUser.getProviderType());
        }

        LoginResponseDto loginResponseDto =new LoginResponseDto(authUtil.genrateAccessToken(user), user.getId());
return ResponseEntity.ok(loginResponseDto);

        // fetch providerType and  ProviderId
//save The Providertype and provider id info with user
// if the user has an account : directy login
        // otherwise first signup and then login
    }
}
