package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Shop setting stored as a key/value pair. */
@Entity
@Table(name = "settings")
@Getter @Setter @NoArgsConstructor
public class Setting {
    @Id
    private String settingKey;
    private String settingValue;
}
