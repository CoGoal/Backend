package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.Category;
import org.springframework.data.jpa.repository.*;

public interface CategoryRepository extends JpaRepository<Category, Long> {

}
