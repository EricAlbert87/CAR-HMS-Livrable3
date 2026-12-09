package ca.uottawa.seg3102.carhms.infrastructure.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.*
import org.springframework.security.web.csrf.CsrfToken
import java.util.UUID

@Configuration
@EnableMethodSecurity
class SecurityConfig {
    @Bean fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder(12)

    @Bean fun userDetailsService(db: JdbcTemplate): UserDetailsService = UserDetailsService { email ->
        val rows = db.query("""SELECT m.email,c.password_hash FROM members m
          JOIN user_credentials c ON c.member_id=m.id WHERE lower(m.email)=lower(?)""".trimIndent(),
          {rs,_ -> rs.getString(1) to rs.getString(2)},email)
        val row = rows.firstOrNull() ?: throw org.springframework.security.core.userdetails.UsernameNotFoundException("Compte inconnu")
        val roles = db.query("""SELECT r.role FROM member_roles r
          JOIN members m ON r.member_id=m.id WHERE lower(m.email)=lower(?)""".trimIndent(), {rs,_ -> rs.getString(1)},email)
        User.withUsername(row.first).password(row.second).authorities(*roles.toTypedArray()).build()
    }

    @Bean fun authenticationManager(config: AuthenticationConfiguration): AuthenticationManager = config.authenticationManager

    @Bean fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val csrf = CookieCsrfTokenRepository.withHttpOnlyFalse()
        csrf.setCookiePath("/")
        http
            .csrf { it.csrfTokenRepository(csrf).csrfTokenRequestHandler(CsrfTokenRequestAttributeHandler()) }
            .authorizeHttpRequests {
                it.requestMatchers("/api/auth/login","/api/auth/csrf","/api/hikers/register").permitAll()
                    .requestMatchers(org.springframework.http.HttpMethod.GET,"/api/hikes","/api/hikes/**","/api/trails","/api/trails/**").permitAll()
                    .anyRequest().authenticated()
            }
            .sessionManagement { it.sessionFixation { fixation -> fixation.migrateSession() } }
            .securityContext { it.securityContextRepository(HttpSessionSecurityContextRepository()) }
            .exceptionHandling {
                it.authenticationEntryPoint { _, response, _ -> response.sendError(401,"Authentification requise") }
                    .accessDeniedHandler { _, response, _ -> response.sendError(403,"Accès refusé") }
            }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .logout { it.disable() }
        return http.build()
    }
}

@Service
class CurrentActor(private val db: JdbcTemplate) {
    fun idOrNull(): UUID? {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication?.isAuthenticated != true || authentication is org.springframework.security.authentication.AnonymousAuthenticationToken)
            return null
        return db.query("SELECT id FROM members WHERE lower(email)=lower(?)",
            { rs, _ -> rs.getObject(1, UUID::class.java) }, authentication.name).firstOrNull()
    }

    fun id(): UUID = idOrNull()
        ?: throw org.springframework.security.access.AccessDeniedException("Connexion requise")

    fun connectedUser(): ConnectedUser {
        val id = id()
        val record = db.query("SELECT email,full_name FROM members WHERE id=?",
            { rs, _ -> rs.getString(1) to rs.getString(2) }, id).first()
        val roles = db.query("SELECT role FROM member_roles WHERE member_id=? ORDER BY role",
            { rs, _ -> rs.getString(1) }, id)
        return ConnectedUser(id, record.first, record.second, roles)
    }
}

data class LoginRequest(val email: String, val password: String)
data class ConnectedUser(val id: UUID, val email: String, val name: String, val roles: List<String>)

@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val manager: AuthenticationManager,
    private val actor: CurrentActor
) {
    private val repository = HttpSessionSecurityContextRepository()
    @GetMapping("/csrf") fun csrf(request: HttpServletRequest): Map<String,String> {
        val token = request.getAttribute(CsrfToken::class.java.name) as CsrfToken
        return mapOf("token" to token.token)
    }

    @PostMapping("/login") fun login(@RequestBody body: LoginRequest, request: HttpServletRequest, response: HttpServletResponse): ConnectedUser {
        val auth = manager.authenticate(UsernamePasswordAuthenticationToken(body.email,body.password))
        request.changeSessionIdSafely()
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = auth
        SecurityContextHolder.setContext(context)
        repository.saveContext(context,request,response)
        return me()
    }
    @GetMapping("/me") fun me(): ConnectedUser = actor.connectedUser()
    @PostMapping("/logout") fun logout(request: HttpServletRequest): Map<String,String> {
        request.getSession(false)?.invalidate()
        SecurityContextHolder.clearContext()
        return mapOf("message" to "Déconnecté")
    }
}

private fun HttpServletRequest.changeSessionIdSafely() {
    if (getSession(false)!=null) changeSessionId() else getSession(true)
}
