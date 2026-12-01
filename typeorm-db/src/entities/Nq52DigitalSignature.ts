import {
  Column,
  CreateDateColumn,
  Entity,
  Index,
  JoinColumn,
  ManyToOne,
  PrimaryGeneratedColumn,
} from 'typeorm';
import { User } from './User';

@Entity({ name: 'nq52_digital_signatures' })
@Index('idx_nq52_sig_doc', ['documentType', 'documentId'])
@Index('idx_nq52_sig_signer', ['signerId'])
@Index('idx_nq52_sig_status', ['status'])
export class Nq52DigitalSignature {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ name: 'document_type', type: 'varchar', length: 50 })
  documentType: string;

  @Column({ name: 'document_id', type: 'bigint' })
  documentId: string;

  @Column({ name: 'signing_role', type: 'varchar', length: 50 })
  signingRole: string;

  @Column({ name: 'signer_id', type: 'bigint' })
  signerId: string;

  @ManyToOne(() => User, { onDelete: 'NO ACTION' })
  @JoinColumn({ name: 'signer_id' })
  signer: User;

  @Column({ name: 'signer_name_snapshot', type: 'varchar', length: 255 })
  signerNameSnapshot: string;

  @Column({ name: 'signer_position', type: 'varchar', length: 100 })
  signerPosition: string;

  @Column({ name: 'work_unit', type: 'varchar', length: 300, default: 'Trường THCS Nguyễn Văn Linh' })
  workUnit: string;

  @Column({ name: 'signature_type', type: 'varchar', length: 50 })
  signatureType: string;

  @Column({ name: 'ca_provider', type: 'varchar', length: 100 })
  caProvider: string;

  @Column({ name: 'cert_subject', type: 'varchar', length: 500, nullable: true })
  certSubject: string | null;

  @Column({ name: 'cert_serial', type: 'varchar', length: 100, nullable: true })
  certSerial: string | null;

  @Column({ name: 'cert_issuer', type: 'varchar', length: 500, nullable: true })
  certIssuer: string | null;

  @Column({ name: 'cert_valid_from', type: 'timestamp', nullable: true })
  certValidFrom: Date | null;

  @Column({ name: 'cert_valid_to', type: 'timestamp', nullable: true })
  certValidTo: Date | null;

  @Column({ name: 'data_hash_sha256', type: 'varchar', length: 128 })
  dataHashSha256: string;

  @Column({ name: 'signature_value', type: 'text' })
  signatureValue: string;

  @Column({ name: 'timestamp_token', type: 'text', nullable: true })
  timestampToken: string | null;

  @Column({ name: 'signed_at', type: 'timestamp' })
  signedAt: Date;

  @Column({ name: 'signature_image_base64', type: 'text', nullable: true })
  signatureImageBase64: string | null;

  @Column({ name: 'transaction_id', type: 'varchar', length: 100, nullable: true })
  transactionId: string | null;

  @Column({ name: 'ip_address', type: 'varchar', length: 50, nullable: true })
  ipAddress: string | null;

  @Column({ name: 'user_agent', type: 'varchar', length: 500, nullable: true })
  userAgent: string | null;

  @Column({ type: 'varchar', length: 30, default: 'VALID' })
  status: string;

  @Column({ name: 'revocation_reason', type: 'varchar', length: 500, nullable: true })
  revocationReason: string | null;

  @Column({ name: 'revoked_at', type: 'timestamp', nullable: true })
  revokedAt: Date | null;

  @CreateDateColumn({ name: 'created_at', type: 'timestamp' })
  createdAt: Date;
}

