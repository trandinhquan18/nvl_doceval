import { AppDataSource } from './data-source';

async function main() {
  await AppDataSource.initialize();
  console.log('Connected to PostgreSQL via TypeORM:', AppDataSource.options.database);

  const entityMetadatas = AppDataSource.entityMetadatas;
  console.log(`\nLoaded ${entityMetadatas.length} TypeORM entities:`);

  for (const meta of entityMetadatas) {
    const [{ count }] = await AppDataSource.query(
      `SELECT COUNT(*)::int AS count FROM "${meta.tableName}"`
    ).catch(() => [{ count: 'N/A (not created yet)' }]);

    console.log(
      `- ${meta.name} -> table "${meta.tableName}" (${meta.columns.length} columns, rows: ${count})`
    );
  }

  await AppDataSource.destroy();
}

main().catch((err) => {
  console.error('TypeORM initialization error:', err);
  process.exit(1);
});

