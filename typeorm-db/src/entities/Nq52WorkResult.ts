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

@Entity({ name: 'nq52_work_results' })
@Unique('uq_nq52_wr_user_period', ['userId', 'evaluationMonth', 'evaluationYear'])
@Index('ix_nq52_wr_user', ['userId'])
@Index('ix_nq52_wr_dept_status', ['departmentId', 'status'])
@Index('ix_nq52_wr_period', ['evaluationYear', 'evaluationMonth'])
export class Nq52WorkResult {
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

  @Column({ name: 'campus_name_snapshot', type: 'varchar', length: 200, nullable: true })
  campusNameSnapshot: string | null;

  @Column({ name: 'evaluation_date_str', type: 'varchar', length: 100, nullable: true })
  evaluationDateStr: string | null;

  @Column({ name: 'total_assigned', type: 'int', default: 0 })
  totalAssigned: number;

  @Column({ name: 'total_completed', type: 'int', default: 0 })
  totalCompleted: number;

  @Column({ name: 'total_uncompleted', type: 'int', default: 0 })
  totalUncompleted: number;

  @Column({ name: 'completion_rate', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  completionRate: string;

  @Column({ name: 'progress_early', type: 'int', default: 0 })
  progressEarly: number;

  @Column({ name: 'progress_on_time', type: 'int', default: 0 })
  progressOnTime: number;

  @Column({ name: 'progress_late', type: 'int', default: 0 })
  progressLate: number;

  @Column({ name: 'on_time_rate', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  onTimeRate: string;

  @Column({ name: 'quality_standard', type: 'int', default: 0 })
  qualityStandard: number;

  @Column({ name: 'quality_exceeded', type: 'int', default: 0 })
  qualityExceeded: number;

  @Column({ name: 'quality_substandard', type: 'int', default: 0 })
  qualitySubstandard: number;

  @Column({ name: 'quality_rate', type: 'decimal', precision: 5, scale: 2, default: '0.00' })
  qualityRate: string;

  @Column({ name: 'summary_notes', type: 'varchar', length: 2000, nullable: true })
  summaryNotes: string | null;

  @Column({ name: 'tasks_data_json', type: 'text', nullable: true })
  tasksDataJson: string | null;

  @Column({ name: 'reviewer_id', type: 'bigint', nullable: true })
  reviewerId: string | null;

  @ManyToOne(() => User, { nullable: true, onDelete: 'NO ACTION' })
  @JoinColumn({ name: 'reviewer_id' })
  reviewer: User | null;

  @Column({ name: 'reviewer_name_snapshot', type: 'varchar', length: 400, nullable: true })
  reviewerNameSnapshot: string | null;

  @Column({ name: 'reviewer_notes', type: 'varchar', length: 2000, nullable: true })
  reviewerNotes: string | null;

  @Column({ name: 'bgh_reviewer_id', type: 'bigint', nullable: true })
  bghReviewerId: string | null;

  @ManyToOne(() => User, { nullable: true, onDelete: 'NO ACTION' })
  @JoinColumn({ name: 'bgh_reviewer_id' })
  bghReviewer: User | null;

  @Column({ name: 'bgh_reviewer_name_snapshot', type: 'varchar', length: 400, nullable: true })
  bghReviewerNameSnapshot: string | null;

  @Column({ name: 'bgh_notes', type: 'varchar', length: 2000, nullable: true })
  bghNotes: string | null;

  @Column({ name: 'bgh_reviewed_at', type: 'timestamp', nullable: true })
  bghReviewedAt: Date | null;

  @Column({ name: 'submitted_at', type: 'timestamp', nullable: true })
  submittedAt: Date | null;

  @Column({ name: 'reviewed_at', type: 'timestamp', nullable: true })
  reviewedAt: Date | null;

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

  @CreateDateColumn({ name: 'created_at', type: 'timestamp' })
  createdAt: Date;

  @UpdateDateColumn({ name: 'updated_at', type: 'timestamp' })
  updatedAt: Date;
}

