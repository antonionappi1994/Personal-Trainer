-- CreateTable
CREATE TABLE "DaySchedule" (
    "id" INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
    "date" TEXT NOT NULL,
    "starts" TEXT NOT NULL
);

-- CreateIndex
CREATE UNIQUE INDEX "DaySchedule_date_key" ON "DaySchedule"("date");
