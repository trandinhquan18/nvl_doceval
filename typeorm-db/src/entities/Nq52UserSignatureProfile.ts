import {
  Column,
  CreateDateColumn,
  Entity,
  Index,
  JoinColumn,
  OneToOne,
  PrimaryGeneratedColumn,
  UpdateDateColumn,
} from 'typeorm';
import { User } from './User';

@Entity({ name: 'nq52_user_signature_profiles' })
@Index('idx_nq52_profile_user', ['userId'])
export class Nq52UserSignatureProfile {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ name: 'user_id', type: 'bigint', unique: true })
  userId: string;

  @OneToOne(() => User, { onDelete: 'CASCADE' })
  @JoinColumn({ name: 'user_id' })
  user: User;

  @Column({ name: 'moet_id', type: 'varchar', length: 50, nullable: true })
  moetId: string | null;

  @Column({ name: 'full_name', type: 'varchar', length: 255, nullable: true })
  fullName: string | null;

  @Column({ type: 'varchar', length: 50, nullable: true })
  dob: string | null;

  @Column({ type: 'varchar', length: 20, nullable: true, default: 'Nam' })
  gender: string | null;

  @Column({ name: 'national_id', type: 'varchar', length: 50, nullable: true })
  nationalId: string | null;

  @Column({ name: 'personal_id', type: 'varchar', length: 50, nullable: true })
  personalId: string | null;

  @Column({
    name: 'registration_status',
    type: 'varchar',
    length: 100,
    nullable: true,
    default: 'Đã duyệt tài khoản',
  })
  registrationStatus: string | null;

  @Column({
    name: 'signature_type',
    type: 'varchar',
    length: 100,
    nullable: true,
    default: 'REMOTE SIGNING',
  })
  signatureType: string | null;

  @Column({
    name: 'ca_provider',
    type: 'varchar',
    length: 255,
    nullable: true,
    default: 'Tập đoàn Bưu chính Viễn thông Việt Nam (VNPT-CA)',
  })
  caProvider: string | null;

  @Column({ name: 'ca_username', type: 'varchar', length: 255, nullable: true })
  caUsername: string | null;

  @Column({ name: 'ca_password', type: 'varchar', length: 255, nullable: true })
  caPassword: string | null;

  @Column({ name: 'last_ca_response', type: 'text', nullable: true })
  lastCaResponse: string | null;

  @Column({ name: 'linked_at', type: 'timestamp', nullable: true })
  linkedAt: Date | null;

  @Column({ name: 'cert_serial', type: 'varchar', length: 100, nullable: true })
  certSerial: string | null;

  @Column({ name: 'cert_subject', type: 'varchar', length: 500, nullable: true })
  certSubject: string | null;

  @Column({ name: 'valid_from', type: 'varchar', length: 50, nullable: true })
  validFrom: string | null;

  @Column({ name: 'valid_to', type: 'varchar', length: 50, nullable: true })
  validTo: string | null;

  @Column({ name: 'owner_info', type: 'varchar', length: 500, nullable: true })
  ownerInfo: string | null;

  @Column({ name: 'signature_image_base64', type: 'text', nullable: true })
  signatureImageBase64: string | null;

  @Column({ name: 'auto_attach_signature', type: 'boolean', nullable: true, default: true })
  autoAttachSignature: boolean | null;

  @CreateDateColumn({ name: 'created_at', type: 'timestamp' })
  createdAt: Date;

  @UpdateDateColumn({ name: 'updated_at', type: 'timestamp' })
  updatedAt: Date;
}

