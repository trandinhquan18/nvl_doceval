import { Column, Entity, ManyToMany, PrimaryGeneratedColumn, Unique } from 'typeorm';
import { Role } from './Role';

@Entity({ name: 'permissions' })
@Unique('uq_permissions_code', ['code'])
export class Permission {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ type: 'varchar', length: 100 })
  code: string;

  @ManyToMany(() => Role, (role) => role.permissions)
  roles: Role[];
}

