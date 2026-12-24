package com.schoolmanagement.transport;

import com.schoolmanagement.people.student.Student;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentTransportRepository extends JpaRepository<StudentTransport, Long> {

    Optional<StudentTransport> findByStudent(Student student);

    long countByStop(RouteStop stop);

    long countByRoute(TransportRoute route);
}
