import {
  Column,
  CreateDateColumn,
  Entity,
  Index,
  JoinColumn,
  ManyToOne,
  PrimaryGeneratedColumn,
  Unique,
  UpdateDateColumn,
} from 'typeorm';
import { Department } from './Department';
import { User } from './User';

@Entity({ name: 'nq52_evaluations' })
@Unique('uq_nq52_user_period', ['userId', 'evaluationMonth', 'evaluationYear'])
@Index('ix_nq52_user', ['userId'])
@Index('ix_nq52_dept_status', ['departmentId', 'status'])
@Index('ix_nq52_period', ['evaluationYear', 'evaluationMonth'])
export class Nq52Evaluation {
  @PrimaryGeneratedColumn({ type: 'bigint' })
  id: string;

  @Column({ name: 'user_id', type: 'bigint' })
  userId: string;

  @ManyToOne(() => User, { onDelete: 'CASCADE' })
  @JoinColumn({ name: 'user_id' })
  user: User;

  @Column({ name: 'department_id', type: 'bigint' })
  departmentId: string;

  @ManyToOne(() => Department)
  @JoinColumn({ name: 'department_id' })
  department: Department;

  @Column({ name: 'evaluation_month', type: 'int' })
  evaluationMonth: number;

  @Column({ name: 'evaluation_year', type: 'int' })
  evaluationYear: number;

  @Column({ type: 'varchar', length: 30, default: 'DRAFT' })
  status: string;

  @Column({ name: 'teacher_name_snapshot', type: 'varchar', length: 400 })
  teacherNameSnapshot: string;

  @Column({ name: 'position_title', type: 'varchar', length: 200, default: 'Giáo viên' })
  positionTitle: string;

  @Column({ name: 'work_unit', type: 'varchar', length: 300, default: 'Trường THCS Nguyễn Văn Linh' })
  workUnit: string;

  @Column({ name: 'department_name_snapshot', type: 'varchar', length: 200 })
  departmentNameSnapshot: string;

  // Điểm cá nhân tự chấm
  @Column({ name: 'self_score_a', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  selfScoreA: string;

  @Column({ name: 'self_score_b', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  selfScoreB: string;

  @Column({ name: 'self_score_c_plus', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  selfScoreCPlus: string;

  @Column({ name: 'self_score_c_minus', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  selfScoreCMinus: string;

  @Column({ name: 'self_total_score', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  selfTotalScore: string;

  @Column({ name: 'self_classification', type: 'varchar', length: 100, nullable: true })
  selfClassification: string | null;

  @Column({ type: 'varchar', length: 2000, nullable: true })
  strengths: string | null;

  @Column({ type: 'varchar', length: 2000, nullable: true })
  weaknesses: string | null;

  // Điểm tổ trưởng đánh giá
  @Column({ name: 'reviewer_score_a', type: 'decimal', precision: 5, scale: 2, nullable: true })
  reviewerScoreA: string | null;

  @Column({ name: 'reviewer_score_b', type: 'decimal', precision: 5, scale: 2, nullable: true })
  reviewerScoreB: string | null;

  @Column({ name: 'reviewer_score_c_plus', type: 'decimal', precision: 5, scale: 2, nullable: true })
  reviewerScoreCPlus: string | null;

  @Column({ name: 'reviewer_score_c_minus', type: 'decimal', precision: 5, scale: 2, nullable: true })
  reviewerScoreCMinus: string | null;

  @Column({ name: 'reviewer_total_score', type: 'decimal', precision: 5, scale: 2, nullable: true })
  reviewerTotalScore: string | null;

  @Column({ name: 'reviewer_classification', type: 'varchar', length: 100, nullable: true })
  reviewerClassification: string | null;

  @Column({ name: 'reviewer_notes', type: 'varchar', length: 2000, nullable: true })
  reviewerNotes: string | null;

  @Column({ name: 'reviewer_id', type: 'bigint', nullable: true })
  reviewerId: string | null;

  @ManyToOne(() => User, { nullable: true, onDelete: 'NO ACTION' })
  @JoinColumn({ name: 'reviewer_id' })
  reviewer: User | null;

  @Column({ name: 'reviewer_name_snapshot', type: 'varchar', length: 400, nullable: true })
  reviewerNameSnapshot: string | null;

  // Điểm Ban Giám Hiệu
  @Column({ name: 'bgh_score_a', type: 'decimal', precision: 5, scale: 2, nullable: true })
  bghScoreA: string | null;

  @Column({ name: 'bgh_score_b', type: 'decimal', precision: 5, scale: 2, nullable: true })
  bghScoreB: string | null;

  @Column({ name: 'bgh_score_c_plus', type: 'decimal', precision: 5, scale: 2, nullable: true })
  bghScoreCPlus: string | null;

  @Column({ name: 'bgh_score_c_minus', type: 'decimal', precision: 5, scale: 2, nullable: true })
  bghScoreCMinus: string | null;

  @Column({ name: 'bgh_total_score', type: 'decimal', precision: 5, scale: 2, nullable: true })
  bghTotalScore: string | null;

  @Column({ name: 'bgh_classification', type: 'varchar', length: 100, nullable: true })
  bghClassification: string | null;

  @Column({ name: 'bgh_notes', type: 'varchar', length: 2000, nullable: true })
  bghNotes: string | null;

  @Column({ name: 'bgh_reviewer_id', type: 'bigint', nullable: true })
  bghReviewerId: string | null;

  @ManyToOne(() => User, { nullable: true, onDelete: 'NO ACTION' })
  @JoinColumn({ name: 'bgh_reviewer_id' })
  bghReviewer: User | null;

  @Column({ name: 'bgh_reviewer_name_snapshot', type: 'varchar', length: 400, nullable: true })
  bghReviewerNameSnapshot: string | null;

  @Column({ name: 'bgh_reviewed_at', type: 'timestamp', nullable: true })
  bghReviewedAt: Date | null;

  @Column({ name: 'criteria_data_json', type: 'text', nullable: true })
  criteriaDataJson: string | null;

  @Column({ name: 'exported_file_name', type: 'varchar', length: 500, nullable: true })
  exportedFileName: string | null;

  @Column({ name: 'exported_file_path', type: 'varchar', length: 500, nullable: true })
  exportedFilePath: string | null;

  @Column({ name: 'exported_file_size', type: 'bigint', nullable: true })
  exportedFileSize: string | null;

  @Column({ name: 'exported_file_type', type: 'varchar', length: 100, nullable: true })
  exportedFileType: string | null;

  @Column({ name: 'exported_at', type: 'timestamp', nullable: true })
  exportedAt: Date | null;

  @Column({ name: 'exported_file_data', type: 'bytea', nullable: true })
  exportedFileData: Buffer | null;

  @Column({ name: 'submitted_at', type: 'timestamp', nullable: true })
  submittedAt: Date | null;

  @Column({ name: 'reviewed_at', type: 'timestamp', nullable: true })
  reviewedAt: Date | null;

  @CreateDateColumn({ name: 'created_at', type: 'timestamp' })
  createdAt: Date;

  @UpdateDateColumn({ name: 'updated_at', type: 'timestamp' })
  updatedAt: Date;
}

