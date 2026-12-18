package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "categories")
@Getter @Setter
public class Category {
    @Id
    private Long id;
    private String name;
    private String description;
}
