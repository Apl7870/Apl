package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class,
        SavedSessionEntity::class,
        PatientEntity::class,
        TestCatalogEntity::class,
        LabReportEntity::class,
        BillingRecordEntity::class,
        LabSettingsEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ArpanLabDatabase : RoomDatabase() {
    abstract fun dao(): ArpanLabDao

    companion object {
        @Volatile
        private var instance: ArpanLabDatabase? = null

        fun getInstance(context: Context): ArpanLabDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ArpanLabDatabase::class.java,
                    "arpan_patho_lab.db",
                )
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { instance = it }
            }
        }

        val defaultTestCatalog: List<TestCatalogEntity> = listOf(
            // Hematology
            TestCatalogEntity(code = "HEM-01", department = "Hematology", testName = "Hemoglobin (Hb)", unit = "g/dL", refRangeMale = "13.0 - 17.0", refRangeFemale = "12.0 - 15.5", refRangeChild = "11.0 - 14.5", method = "Cyanmethemoglobin", rate = 120.0),
            TestCatalogEntity(code = "HEM-02", department = "Hematology", testName = "Total Leukocyte Count (WBC)", unit = "/cumm", refRangeMale = "4000 - 11000", refRangeFemale = "4000 - 11000", refRangeChild = "5000 - 13500", method = "Automated Impedance", rate = 120.0),
            TestCatalogEntity(code = "HEM-03", department = "Hematology", testName = "RBC Count", unit = "mill/cumm", refRangeMale = "4.5 - 5.5", refRangeFemale = "3.8 - 4.8", refRangeChild = "4.0 - 5.2", method = "Automated Impedance", rate = 100.0),
            TestCatalogEntity(code = "HEM-04", department = "Hematology", testName = "PCV / Hematocrit", unit = "%", refRangeMale = "40.0 - 50.0", refRangeFemale = "36.0 - 46.0", refRangeChild = "34.0 - 44.0", method = "Calculated", rate = 80.0),
            TestCatalogEntity(code = "HEM-05", department = "Hematology", testName = "MCV", unit = "fL", refRangeMale = "83.0 - 101.0", refRangeFemale = "83.0 - 101.0", refRangeChild = "75.0 - 95.0", method = "Calculated", rate = 50.0),
            TestCatalogEntity(code = "HEM-06", department = "Hematology", testName = "MCH", unit = "pg", refRangeMale = "27.0 - 32.0", refRangeFemale = "27.0 - 32.0", refRangeChild = "24.0 - 30.0", method = "Calculated", rate = 50.0),
            TestCatalogEntity(code = "HEM-07", department = "Hematology", testName = "MCHC", unit = "g/dL", refRangeMale = "31.5 - 34.5", refRangeFemale = "31.5 - 34.5", refRangeChild = "31.0 - 35.0", method = "Calculated", rate = 50.0),
            TestCatalogEntity(code = "HEM-08", department = "Hematology", testName = "Platelet Count", unit = "lakhs/cumm", refRangeMale = "1.50 - 4.50", refRangeFemale = "1.50 - 4.50", refRangeChild = "1.50 - 4.50", method = "Automated Impedance", rate = 150.0),
            TestCatalogEntity(code = "HEM-09", department = "Hematology", testName = "ESR (Westergren)", unit = "mm/hr", refRangeMale = "0 - 15", refRangeFemale = "0 - 20", refRangeChild = "0 - 10", method = "Westergren", rate = 100.0),
            // Biochemistry / Diabetes
            TestCatalogEntity(code = "BIO-01", department = "Biochemistry", testName = "Fasting Blood Sugar (FBS)", unit = "mg/dL", refRangeMale = "70 - 100", refRangeFemale = "70 - 100", refRangeChild = "70 - 100", method = "GOD-POD", rate = 80.0),
            TestCatalogEntity(code = "BIO-02", department = "Biochemistry", testName = "Post-Prandial Blood Sugar (PPBS)", unit = "mg/dL", refRangeMale = "70 - 140", refRangeFemale = "70 - 140", refRangeChild = "70 - 140", method = "GOD-POD", rate = 80.0),
            TestCatalogEntity(code = "BIO-03", department = "Biochemistry", testName = "Random Blood Sugar (RBS)", unit = "mg/dL", refRangeMale = "70 - 140", refRangeFemale = "70 - 140", refRangeChild = "70 - 140", method = "GOD-POD", rate = 70.0),
            TestCatalogEntity(code = "BIO-04", department = "Biochemistry", testName = "HbA1c (Glycated Hemoglobin)", unit = "%", refRangeMale = "4.0 - 5.6", refRangeFemale = "4.0 - 5.6", refRangeChild = "4.0 - 5.6", method = "HPLC", rate = 550.0),
            // Lipid Profile
            TestCatalogEntity(code = "LIP-01", department = "Lipid Profile", testName = "Total Cholesterol", unit = "mg/dL", refRangeMale = "< 200", refRangeFemale = "< 200", refRangeChild = "< 170", method = "CHOD-PAP", rate = 200.0),
            TestCatalogEntity(code = "LIP-02", department = "Lipid Profile", testName = "Triglycerides", unit = "mg/dL", refRangeMale = "< 150", refRangeFemale = "< 150", refRangeChild = "< 130", method = "GPO-PAP", rate = 220.0),
            TestCatalogEntity(code = "LIP-03", department = "Lipid Profile", testName = "HDL Cholesterol", unit = "mg/dL", refRangeMale = "> 40", refRangeFemale = "> 50", refRangeChild = "> 45", method = "Direct Homogeneous", rate = 250.0),
            TestCatalogEntity(code = "LIP-04", department = "Lipid Profile", testName = "LDL Cholesterol", unit = "mg/dL", refRangeMale = "< 100", refRangeFemale = "< 100", refRangeChild = "< 110", method = "Friedewald / Direct", rate = 250.0),
            // Liver Function
            TestCatalogEntity(code = "LFT-01", department = "Liver Function", testName = "Total Bilirubin", unit = "mg/dL", refRangeMale = "0.2 - 1.2", refRangeFemale = "0.2 - 1.2", refRangeChild = "0.2 - 1.0", method = "Jendrassik-Grof", rate = 180.0),
            TestCatalogEntity(code = "LFT-02", department = "Liver Function", testName = "Direct Bilirubin", unit = "mg/dL", refRangeMale = "0.0 - 0.3", refRangeFemale = "0.0 - 0.3", refRangeChild = "0.0 - 0.3", method = "Diazo", rate = 180.0),
            TestCatalogEntity(code = "LFT-03", department = "Liver Function", testName = "SGOT (AST)", unit = "U/L", refRangeMale = "10 - 40", refRangeFemale = "10 - 35", refRangeChild = "10 - 45", method = "IFCC Kinetic", rate = 200.0),
            TestCatalogEntity(code = "LFT-04", department = "Liver Function", testName = "SGPT (ALT)", unit = "U/L", refRangeMale = "10 - 45", refRangeFemale = "10 - 35", refRangeChild = "10 - 40", method = "IFCC Kinetic", rate = 200.0),
            TestCatalogEntity(code = "LFT-05", department = "Liver Function", testName = "Alkaline Phosphatase (ALP)", unit = "U/L", refRangeMale = "40 - 129", refRangeFemale = "35 - 104", refRangeChild = "60 - 300", method = "pNPP Kinetic", rate = 220.0),
            TestCatalogEntity(code = "LFT-06", department = "Liver Function", testName = "Serum Albumin", unit = "g/dL", refRangeMale = "3.5 - 5.2", refRangeFemale = "3.5 - 5.2", refRangeChild = "3.8 - 5.4", method = "BCG", rate = 160.0),
            // Kidney Function
            TestCatalogEntity(code = "KFT-01", department = "Kidney Function", testName = "Blood Urea", unit = "mg/dL", refRangeMale = "15 - 40", refRangeFemale = "15 - 40", refRangeChild = "10 - 35", method = "Urease-GLDH", rate = 150.0),
            TestCatalogEntity(code = "KFT-02", department = "Kidney Function", testName = "Serum Creatinine", unit = "mg/dL", refRangeMale = "0.7 - 1.3", refRangeFemale = "0.6 - 1.1", refRangeChild = "0.3 - 0.7", method = "Jaffe Compensated", rate = 150.0),
            TestCatalogEntity(code = "KFT-03", department = "Kidney Function", testName = "Serum Uric Acid", unit = "mg/dL", refRangeMale = "3.5 - 7.2", refRangeFemale = "2.6 - 6.0", refRangeChild = "2.0 - 5.5", method = "Uricase-POD", rate = 180.0),
            TestCatalogEntity(code = "KFT-04", department = "Kidney Function", testName = "Serum Calcium", unit = "mg/dL", refRangeMale = "8.6 - 10.2", refRangeFemale = "8.6 - 10.2", refRangeChild = "8.8 - 10.8", method = "Arsenazo III", rate = 200.0),
            // Electrolytes
            TestCatalogEntity(code = "ELY-01", department = "Electrolytes", testName = "Sodium (Na+)", unit = "mEq/L", refRangeMale = "136 - 145", refRangeFemale = "136 - 145", refRangeChild = "135 - 145", method = "ISE", rate = 200.0),
            TestCatalogEntity(code = "ELY-02", department = "Electrolytes", testName = "Potassium (K+)", unit = "mEq/L", refRangeMale = "3.5 - 5.1", refRangeFemale = "3.5 - 5.1", refRangeChild = "3.4 - 4.7", method = "ISE", rate = 200.0),
            TestCatalogEntity(code = "ELY-03", department = "Electrolytes", testName = "Chloride (Cl-)", unit = "mEq/L", refRangeMale = "98 - 107", refRangeFemale = "98 - 107", refRangeChild = "98 - 107", method = "ISE", rate = 200.0),
            // Thyroid Profile
            TestCatalogEntity(code = "THY-01", department = "Thyroid", testName = "TSH", unit = "µIU/mL", refRangeMale = "0.40 - 4.50", refRangeFemale = "0.40 - 4.50", refRangeChild = "0.70 - 6.40", method = "CLIA", rate = 350.0),
            TestCatalogEntity(code = "THY-02", department = "Thyroid", testName = "Total T3", unit = "ng/dL", refRangeMale = "80 - 200", refRangeFemale = "80 - 200", refRangeChild = "90 - 240", method = "CLIA", rate = 300.0),
            TestCatalogEntity(code = "THY-03", department = "Thyroid", testName = "Total T4", unit = "µg/dL", refRangeMale = "5.1 - 14.1", refRangeFemale = "5.1 - 14.1", refRangeChild = "6.4 - 13.3", method = "CLIA", rate = 300.0),
            // Serology & Vitamins
            TestCatalogEntity(code = "SER-01", department = "Serology", testName = "C-Reactive Protein (CRP)", unit = "mg/L", refRangeMale = "< 6.0", refRangeFemale = "< 6.0", refRangeChild = "< 5.0", method = "Turbidimetry", rate = 350.0),
            TestCatalogEntity(code = "SER-02", department = "Serology", testName = "Dengue NS1 Antigen", unit = "Qualitative", refRangeMale = "Negative", refRangeFemale = "Negative", refRangeChild = "Negative", method = "Rapid ICT", rate = 600.0),
            TestCatalogEntity(code = "VIT-01", department = "Vitamins", testName = "Vitamin D (25-OH)", unit = "ng/mL", refRangeMale = "30.0 - 100.0", refRangeFemale = "30.0 - 100.0", refRangeChild = "30.0 - 100.0", method = "CLIA", rate = 950.0),
            TestCatalogEntity(code = "VIT-02", department = "Vitamins", testName = "Vitamin B12", unit = "pg/mL", refRangeMale = "211 - 911", refRangeFemale = "211 - 911", refRangeChild = "250 - 950", method = "CLIA", rate = 850.0),
            // Clinical Pathology
            TestCatalogEntity(code = "CLP-01", department = "Clinical Pathology", testName = "Urine Routine & Microscopy", unit = "Panel", refRangeMale = "Normal / Nil", refRangeFemale = "Normal / Nil", refRangeChild = "Normal / Nil", method = "Dipstick & Microscopy", rate = 150.0),
        )
    }
}
