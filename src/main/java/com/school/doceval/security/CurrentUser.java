package com.school.doceval.security;

import com.school.doceval.user.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Set;

/**
 * Đối tượng chứa thông tin user đăng nhập hiện tại trong SecurityContext.
 * Quyền (authorities) được tải từ DB, không tin JWT.
 */
public class CurrentUser implements UserDetails {

    private final Long id;
    private final String email;
    private final String fullName;
    private final String positionTitle;
    private final boolean deptLeaderByProfile;
    private final boolean principalByProfile;
    private final boolean bghByProfile;
    private final boolean passwordChanged;
    private final String passwordHash;
    private final boolean enabled;
    private final Set<GrantedAuthority> authorities;

    public CurrentUser(User user, Set<GrantedAuthority> authorities) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.fullName = user.getFullName();
        this.positionTitle = user.getPositionTitle();
        this.deptLeaderByProfile = user.isDepartmentHeadByPositionGroup();
        this.principalByProfile = user.isPrincipalByPositionGroup();
        this.bghByProfile = user.isBghByPositionGroup();
        this.passwordChanged = user.isPasswordChanged();
        this.passwordHash = user.getPasswordHash();
        this.enabled = user.getStatus() == com.school.doceval.user.UserStatus.ACTIVE;
        this.authorities = authorities;
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getPositionTitle() { return positionTitle; }
    public boolean isDeptLeaderByProfile() { return deptLeaderByProfile; }
    public boolean isPrincipalByProfile() { return principalByProfile; }
    public boolean isBghByProfile() { return bghByProfile; }
    public boolean isPasswordChanged() { return passwordChanged; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return enabled; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return enabled; }
}
