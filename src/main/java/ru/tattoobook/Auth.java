package ru.tattoobook;
import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
@Configuration
class SecurityConfig {
    @Bean BCryptPasswordEncoder encoder(){return new BCryptPasswordEncoder();}
    @Bean HttpSessionSecurityContextRepository contexts(){return new HttpSessionSecurityContextRepository();}
    @Bean HttpSessionCsrfTokenRepository csrfRepository(){return new HttpSessionCsrfTokenRepository();}
    @Bean SecurityFilterChain chain(HttpSecurity h,HttpSessionSecurityContextRepository contexts,HttpSessionCsrfTokenRepository csrf) throws Exception {
        return h.securityContext(c->c.securityContextRepository(contexts)).csrf(c->c.csrfTokenRepository(csrf)).authorizeHttpRequests(a->a.anyRequest().permitAll()).exceptionHandling(e->e.accessDeniedHandler((req,res,ex)->{res.setStatus(403);res.setContentType("application/json;charset=UTF-8");res.getWriter().write("{\"code\":\"CSRF_INVALID\",\"message\":\"Обновите страницу.\"}");})).logout(l->l.disable()).build();
    }
    @Bean ApplicationRunner admin(Store s,BCryptPasswordEncoder encoder,@Value("${tattoo.admin.email}") String email,@Value("${tattoo.admin.password}") String pass){return args->{if(!email.isBlank()&&!pass.isBlank()&&!s.exists("SELECT 1 FROM staff WHERE lower(email)=lower(?)",email)){if(pass.length()<8||pass.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new IllegalArgumentException("ADMIN_PASSWORD: 8–72 bytes");s.update("INSERT INTO staff(email,password_hash,role_code) VALUES (?,?,'ADMIN')",email,encoder.encode(pass));}};}
}
@Service
class Auth {
    record Staff(long staffId,String role,Long masterId) {}
    final Store s; final BCryptPasswordEncoder encoder;
    Auth(Store s,BCryptPasswordEncoder encoder){this.s=s;this.encoder=encoder;}
    Staff login(Map<String,Object> body){var rows=s.list("SELECT s.id,s.password_hash,s.role_code,m.id AS master_id,m.is_active FROM staff s LEFT JOIN masters m ON m.staff_id=s.id WHERE lower(s.email)=lower(?)",Store.email(body,"email"));String pass=Objects.toString(body.get("password"),"");if(pass.isEmpty()||pass.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new ApiError(401,"INVALID_CREDENTIALS","Проверьте email и пароль.");if(rows.isEmpty()||!encoder.matches(pass,(String)rows.getFirst().get("passwordHash")))throw new ApiError(401,"INVALID_CREDENTIALS","Проверьте email и пароль.");return staff(rows.getFirst());}
    Staff current(){var a=SecurityContextHolder.getContext().getAuthentication();if(a==null||!(a.getPrincipal() instanceof Long id))throw new ApiError(401,"AUTH_REQUIRED","Войдите в систему.");return staff(s.one("SELECT s.id,s.role_code,m.id AS master_id,m.is_active FROM staff s LEFT JOIN masters m ON m.staff_id=s.id WHERE s.id=?",id));}
    Staff require(String role){var a=current();if(!a.role.equals(role))throw ApiError.denied();return a;}
    void owner(Staff a,long id){if(a.role.equals("MASTER")&&!Objects.equals(a.masterId,id))throw ApiError.denied();}
    private Staff staff(Map<String,Object> row){String role=(String)row.get("roleCode");Long id=(Long)row.get("masterId");if(role.equals("MASTER")&&(id==null||!Boolean.TRUE.equals(row.get("isActive"))))throw ApiError.denied();return new Staff(((Number)row.get("id")).longValue(),role,id);}
}
@RestController @RequestMapping("/api")
class AuthController {
    final Auth auth;final HttpSessionSecurityContextRepository contexts;final HttpSessionCsrfTokenRepository csrf;
    AuthController(Auth a,HttpSessionSecurityContextRepository c,HttpSessionCsrfTokenRepository csrf){auth=a;contexts=c;this.csrf=csrf;}
    @GetMapping("/csrf") Map<String,String> token(CsrfToken t){return Map.of("token",t.getToken(),"headerName",t.getHeaderName());}
    @GetMapping("/auth/me") Auth.Staff me(){return auth.current();}
    @PostMapping("/auth/login") Auth.Staff login(@RequestBody Map<String,Object> b,HttpServletRequest req,HttpServletResponse res){var staff=auth.login(b);req.getSession(true);req.changeSessionId();var context=SecurityContextHolder.createEmptyContext();context.setAuthentication(new UsernamePasswordAuthenticationToken(staff.staffId(),null,List.of(new SimpleGrantedAuthority("ROLE_"+staff.role()))));SecurityContextHolder.setContext(context);contexts.saveContext(context,req,res);csrf.saveToken(null,req,res);return staff;}
    @PostMapping("/auth/logout") ResponseEntity<Void> logout(HttpServletRequest req){var session=req.getSession(false);if(session!=null)session.invalidate();SecurityContextHolder.clearContext();return ResponseEntity.noContent().build();}
}
