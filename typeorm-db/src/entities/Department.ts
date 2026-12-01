import { Column, Entity, OneToMany, PrimaryGeneratedColumn, Unique } from 'typeorm';
import { User } from './User';

@Entity({ name: 'departments' })
@Unique('uq_departments_name', ['name'])
export class Department {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ type: 'varchar', length: 200 })
  name: string;

  @OneToMany(() => User, (user) => user.department)
  users: User[];
}

