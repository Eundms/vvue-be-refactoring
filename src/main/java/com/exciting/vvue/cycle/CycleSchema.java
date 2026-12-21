package com.exciting.vvue.cycle;

import com.exciting.vvue.user.model.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

// Match V26 on ddl-auto installations. CycleStore owns the versioned writes.
@Entity
@Table(name = "private_cycle")
class CycleSchema {
  @Id
  @Column(name = "owner_id")
  Long ownerId;

  @MapsId
  @OneToOne(optional = false, fetch = FetchType.LAZY)
  @JoinColumn(name = "owner_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  User owner;

  @Column(nullable = false)
  long revision;

  @Column(nullable = false, columnDefinition = "LONGTEXT")
  String payload;
}
