package edu.stankin.cogoalmain.db.repo;
import edu.stankin.cogoalmain.db.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import java.util.Optional;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
    Optional<UserProfile> findByUsernameKey(String usernameKey);

    @Modifying
    @Query("update UserProfile u set u.coins = u.coins + :amount where u.id = :id")
    void reward(Long id, int amount);
}
