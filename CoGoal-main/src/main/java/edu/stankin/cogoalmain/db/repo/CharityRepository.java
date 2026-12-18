package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.Charity;
import org.springframework.data.jpa.repository.*;
import java.util.*;

public interface CharityRepository extends JpaRepository<Charity, Long> {
    List<Charity> findByActiveTrueOrderById();
}
