import { Column, Entity, OneToMany, PrimaryGeneratedColumn, Unique } from 'typeorm';
import { User } from './User';

@Entity({ name: 'campuses' })
@Unique('uq_campuses_name', ['name'])
export class Campus {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ type: 'varchar', length: 200 })
  name: string;

  @Column({ name: 'is_default', type: 'boolean', default: false })
  isDefault: boolean;

  @OneToMany(() => User, (user) => user.campus)
  users: User[];
}

