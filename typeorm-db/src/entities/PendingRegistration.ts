import { Column, CreateDateColumn, Entity, PrimaryGeneratedColumn, Unique } from 'typeorm';

@Entity({ name: 'pending_registrations' })
@Unique('uq_pending_registrations_email', ['email'])
export class PendingRegistration {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ type: 'varchar', length: 150 })
  email: string;

  @Column({ name: 'last_name', type: 'varchar', length: 50 })
  lastName: string;

  @Column({ name: 'given_name', type: 'varchar', length: 80 })
  givenName: string;

  @Column({ name: 'password_hash', type: 'varchar', length: 255 })
  passwordHash: string;

  @Column({ name: 'department_id', type: 'bigint' })
  departmentId: string;

  @Column({ name: 'campus_id', type: 'bigint' })
  campusId: string;

  @Column({ name: 'code_hash', type: 'varchar', length: 500 })
  codeHash: string;

  @Column({ name: 'expires_at', type: 'timestamp' })
  expiresAt: Date;

  @Column({ type: 'int', default: 0 })
  attempts: number;

  @Column({ name: 'last_sent_at', type: 'timestamp', default: () => 'CURRENT_TIMESTAMP' })
  lastSentAt: Date;

  @CreateDateColumn({ name: 'created_at', type: 'timestamp' })
  createdAt: Date;
}

