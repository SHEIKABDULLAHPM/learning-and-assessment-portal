package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.InstructorTypeAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InstructorTypeAssignmentRepository extends JpaRepository<InstructorTypeAssignment, Long> {
    List<InstructorTypeAssignment> findByUser_UserId(Integer userId);

    // True bulk deletes executed immediately against the DB (flushAutomatically
    // so no pending removes are left queued in the persistence context). Without
    // @Query, the derived deleteBy... loads entities and queues EntityManager
    // remove() calls that are NOT flushed before the next INSERT — so saving new
    // assignments for the same user (IDENTITY id) hit the still-present old rows
    // and failed with `Duplicate entry ... uk_user_type`.
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM InstructorTypeAssignment a WHERE a.user.userId = :userId")
    void deleteByUser_UserId(@Param("userId") Integer userId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM InstructorTypeAssignment a WHERE a.type.typeId = :typeId")
    void deleteByType_TypeId(@Param("typeId") Long typeId);

    boolean existsByUser_UserIdAndType_TypeId(Integer userId, Long typeId);
    boolean existsByUser_UserId(Integer userId);

    @Query("SELECT a.type.typeId FROM InstructorTypeAssignment a WHERE a.user.userId = :userId")
    List<Long> findAssignedTypeIdsByUserId(@Param("userId") Integer userId);
}
