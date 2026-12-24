package com.schoolmanagement.transport;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.UUID;

/** Which route and stop a child uses (owner, 2026-12-24, V91): one at a time. */
@Entity
@Table(name = "student_transport")
public class StudentTransport extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private TransportRoute route;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stop_id", nullable = false)
    private RouteStop stop;

    protected StudentTransport() {
    }

    public StudentTransport(Student student) {
        this.student = student;
    }

    public void use(TransportRoute route, RouteStop stop) {
        this.route = route;
        this.stop = stop;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public TransportRoute getRoute() {
        return route;
    }

    public RouteStop getStop() {
        return stop;
    }
}
