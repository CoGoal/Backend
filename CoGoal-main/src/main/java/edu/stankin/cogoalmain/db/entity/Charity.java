package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "charities")
@Getter @Setter
public class Charity {
    @Id
    private Long id;
    private String name;
    private String description;
    private String websiteUrl;
    private boolean active;
}
