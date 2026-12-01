import {
  Column,
  CreateDateColumn,
  Entity,
  Index,
  JoinColumn,
  JoinTable,
  ManyToMany,
  ManyToOne,
  PrimaryGeneratedColumn,
  Unique,
  UpdateDateColumn,
} from 'typeorm';
import { Campus } from './Campus';
import { Department } from './Department';
import { Role } from './Role';

@Entity({ name: 'users' })
@Unique('uq_users_email', ['email'])
@Index('ix_users_email', ['email'])
@Index('ix_users_status', ['status'])
export class User {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ name: 'last_name', type: 'varchar', length: 100 })
  lastName: string;

  @Column({ name: 'given_name', type: 'varchar', length: 200 })
  givenName: string;

  @Column({ type: 'varchar', length: 320 })
  email: string;

  @Column({ name: 'password_hash', type: 'varchar', length: 500 })
  passwordHash: string;

  @Column({ name: 'department_id', type: 'bigint', nullable: true })
  departmentId: string | null;

  @ManyToOne(() => Department, (dept) => dept.users, { nullable: true })
  @JoinColumn({ name: 'department_id' })
  department: Department | null;

  @Column({ name: 'campus_id', type: 'bigint', nullable: true })
  campusId: string | null;

  @ManyToOne(() => Campus, (campus) => campus.users, { nullable: true })
  @JoinColumn({ name: 'campus_id' })
  campus: Campus | null;

  @Column({ type: 'varchar', length: 30, default: 'PENDING_EMAIL' })
  status: string;

  @Column({ name: 'lock_reason', type: 'varchar', length: 1000, nullable: true })
  lockReason: string | null;

  @Column({ name: 'locked_at', type: 'timestamp', nullable: true })
  lockedAt: Date | null;

  @Column({ name: 'token_version', type: 'int', default: 0 })
  tokenVersion: number;

  @Column({ name: 'failed_login_count', type: 'int', default: 0 })
  failedLoginCount: number;

  @Column({ name: 'locked_until', type: 'timestamp', nullable: true })
  lockedUntil: Date | null;

  @CreateDateColumn({ name: 'created_at', type: 'timestamp' })
  createdAt: Date;

  @UpdateDateColumn({ name: 'updated_at', type: 'timestamp' })
  updatedAt: Date;

  @ManyToMany(() => Role, (role) => role.users)
  @JoinTable({
    name: 'user_roles',
    joinColumn: { name: 'user_id', referencedColumnName: 'id' },
    inverseJoinColumn: { name: 'role_id', referencedColumnName: 'id' },
  })
  roles: Role[];
}

