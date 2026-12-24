package com.schoolmanagement.people.hiring;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.Arrays;
import java.util.List;

/**
 * The school's apply link (owner, 2026-12-16, V88): its code, whether it is open, and the posts candidates may apply
 * for, one a line. One per school. The code is the only key to the public form; a new code stops the old link at once.
 */
@Entity
@Table(name = "hiring_apply_links")
public class HiringApplyLink extends TenantAware {

    @Column(name = "code", nullable = false, length = 64)
    private String code;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "open_posts", nullable = false, length = 2000)
    private String openPosts = "";

    protected HiringApplyLink() {
    }

    public HiringApplyLink(String code) {
        this.code = code;
    }

    public void newCode(String code) {
        this.code = code;
    }

    public void open(boolean enabled, List<String> posts) {
        this.enabled = enabled;
        this.openPosts = String.join("\n", posts);
    }

    public String getCode() {
        return code;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public List<String> openPosts() {
        return openPosts.isBlank() ? List.of() : Arrays.stream(openPosts.split("\n")).filter(p -> !p.isBlank()).toList();
    }
}
