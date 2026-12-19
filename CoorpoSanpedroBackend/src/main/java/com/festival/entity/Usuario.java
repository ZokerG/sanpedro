package com.festival.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.List;

@Entity
@Table(name = "usuarios")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario extends BaseEntity implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false, length = 100)
    private String apellido;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String password;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "rol_id")
    private Rol rol;

    @Column(nullable = false)
    private boolean activo = true;

    /**
     * Planta única del esquema anterior. Solo se lee para migrar a {@link #plantas}; no usar.
     * @deprecated reemplazado por {@link #plantas}
     */
    @Deprecated
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "planta_id")
    private Planta planta;

    /** Plantas a cargo (solo para el rol ENCARGADO_PLANTA). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "usuario_plantas",
            joinColumns = @JoinColumn(name = "usuario_id"),
            inverseJoinColumns = @JoinColumn(name = "planta_id"))
    @Builder.Default
    private Set<Planta> plantas = new HashSet<>();

    /** Perfil de acceso al panel (módulos que ve). Null = sin acceso al panel, salvo el super administrador. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "perfil_acceso_id")
    private PerfilAcceso perfilAcceso;

    public boolean esSuperAdmin() {
        return rol != null && "SUPER_ADMIN".equals(rol.getNombre());
    }

    /** Módulos del panel que puede usar: todos si es super administrador; los de su perfil si está activo. */
    public Set<ModuloPanel> modulos() {
        if (esSuperAdmin()) return EnumSet.allOf(ModuloPanel.class);
        if (perfilAcceso == null || !perfilAcceso.isActivo()) return EnumSet.noneOf(ModuloPanel.class);
        return perfilAcceso.getModulos().isEmpty() ? EnumSet.noneOf(ModuloPanel.class) : EnumSet.copyOf(perfilAcceso.getModulos());
    }

    /** Entra al panel web: super administrador, o usuario activo con un perfil de acceso activo. */
    public boolean tieneAccesoPanel() {
        return activo && (esSuperAdmin() || (perfilAcceso != null && perfilAcceso.isActivo()));
    }

    // Métodos requeridos de UserDetails (Spring Security)

    /** ROLE_<rol>; y si entra al panel, PANEL más MOD_<MODULO> por cada módulo (los exige SecurityConfig). */
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> a = new ArrayList<>();
        if (rol != null) a.add(new SimpleGrantedAuthority("ROLE_" + rol.getNombre()));
        if (tieneAccesoPanel()) {
            a.add(new SimpleGrantedAuthority("PANEL"));
            for (ModuloPanel m : modulos()) a.add(new SimpleGrantedAuthority("MOD_" + m.name()));
        }
        return a;
    }

    @Override
    public String getUsername() {
        return this.email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return this.activo;
    }
}
