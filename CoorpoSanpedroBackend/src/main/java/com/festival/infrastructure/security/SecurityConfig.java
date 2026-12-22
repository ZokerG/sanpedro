package com.festival.infrastructure.security;

import com.festival.entity.ModuloPanel;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;

    /** Dominios de la web que pueden llamar al backend, separados por coma (p. ej. el de Amplify). */
    @org.springframework.beans.factory.annotation.Value("${app.cors.origenes:}")
    private String origenesCors;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        // Único acceso público: los logins (web y app)
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/app/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/renovar").hasAuthority("PANEL")
                        // Marca de la empresa (nombre, colores, logo): la necesita el login antes de autenticar
                        .requestMatchers(HttpMethod.GET, "/api/configuracion/marca", "/api/configuracion/marca/logo").permitAll()
                        // Para que Spring pueda responder errores sin exigir token
                        .requestMatchers("/error").permitAll()
                        // Google vuelve aquí tras conceder el permiso del correo (protegido con "state" de un solo uso)
                        .requestMatchers(HttpMethod.GET, "/api/correo/oauth/callback").permitAll()
                        // Solo el super administrador gestiona cuentas y contraseñas ajenas
                        .requestMatchers("/api/usuarios/**").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/api/personal/*/password").hasRole(Roles.SUPER_ADMIN)
                        // Permisos (perfiles de acceso y su asignación): solo el super administrador, sin excepción
                        .requestMatchers("/api/configuracion/permisos/**").hasRole(Roles.SUPER_ADMIN)
                        // Lectores de huella: cualquiera con Configuración los ve; solo el super administrador los crea o edita
                        .requestMatchers(HttpMethod.POST, "/api/configuracion/lectores/**").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/api/configuracion/lectores/**").hasRole(Roles.SUPER_ADMIN)
                        // Los cargos se crean y editan solo por el super administrador (también por /api/roles)
                        .requestMatchers(HttpMethod.POST, "/api/roles/**").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.PUT, "/api/roles/**").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.PATCH, "/api/roles/**").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.DELETE, "/api/roles/**").hasRole(Roles.SUPER_ADMIN)
                        // Conectar o desconectar el correo de la empresa (ver el estado es de cualquier admin)
                        .requestMatchers(HttpMethod.GET, "/api/correo/conexion/autorizar").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.DELETE, "/api/correo/conexion").hasRole(Roles.SUPER_ADMIN)
                        .requestMatchers(HttpMethod.POST, "/api/correo/revisar").hasRole(Roles.SUPER_ADMIN)

                        // Cualquier usuario autenticado
                        .requestMatchers(HttpMethod.GET, "/api/noticias/**").authenticated()
                        .requestMatchers("/api/cuenta/**").authenticated()

                        // App de la encargada de planta: su planta y el registro de asistencia con foto
                        .requestMatchers("/api/encargado/**").hasRole(Roles.ENCARGADO_PLANTA)

                        // ─── Panel por módulos (perfil de acceso; el super administrador los tiene todos) ───
                        // Catálogos que usan los formularios de varios módulos: cualquier usuario del panel, solo lectura
                        .requestMatchers(HttpMethod.GET, "/api/plantas", "/api/plantas/*/areas", "/api/plantas/*/turnos",
                                "/api/bancos/**", "/api/tipos-cuenta-bancaria/**", "/api/roles/**", "/api/personal/opciones",
                                "/api/configuracion/tipos-personal")
                                .hasAuthority(Roles.PANEL)
                        // Configuración (empresa y cargos); la marca pública y los permisos ya se resolvieron arriba
                        .requestMatchers("/api/configuracion/empresa/**", "/api/configuracion/cargos/**", "/api/configuracion/lectores/**",
                                "/api/configuracion/tipos-personal/**")
                                .hasAuthority(Roles.modulo(ModuloPanel.CONFIGURACION))
                        .requestMatchers("/api/asistencia/**").hasAuthority(Roles.modulo(ModuloPanel.ASISTENCIA))
                        .requestMatchers("/api/programacion/**").hasAuthority(Roles.modulo(ModuloPanel.PROGRAMACION))
                        .requestMatchers("/api/personal/**").hasAuthority(Roles.modulo(ModuloPanel.TRABAJADORES))
                        .requestMatchers("/api/plantas/**", "/api/areas/**", "/api/turnos/**", "/api/encargados/**")
                                .hasAuthority(Roles.modulo(ModuloPanel.PLANTAS))
                        .requestMatchers("/api/contratos/**", "/api/clientes/**", "/api/correo/**")
                                .hasAuthority(Roles.modulo(ModuloPanel.CONTRATOS))
                        .requestMatchers("/api/finanzas/**").hasAuthority(Roles.modulo(ModuloPanel.FINANZAS))
                        .requestMatchers("/api/nomina/**").hasAuthority(Roles.modulo(ModuloPanel.NOMINA))

                        // Todo lo demás (rutas no clasificadas o nuevas): solo el super administrador
                        .anyRequest().hasRole(Roles.SUPER_ADMIN))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write(
                                    "{\"message\":\"Token expirado o inválido. Por favor inicia sesión de nuevo.\",\"error\":\"Unauthorized\"}");
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write(
                                    "{\"message\":\"No tienes permisos para esta acción\",\"error\":\"Forbidden\"}");
                        }))
                .authenticationProvider(authenticationProvider())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    static List<String> origenes(String valor) {
        List<String> l = valor == null ? List.of() : java.util.Arrays.stream(valor.split(","))
                .map(String::trim).filter(x -> !x.isEmpty()).toList();
        return l.isEmpty() ? List.of("http://localhost:*") : l;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(origenes(origenesCors));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
