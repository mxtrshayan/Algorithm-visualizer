package studio.algo;
import org.junit.jupiter.api.Test;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.nio.file.*;
class ExcelFixturesTest {
    @Test void generateBrowserFixtures() throws Exception {
        Path dir=Path.of("target","fixtures");Files.createDirectories(dir);
        for(boolean modern:new boolean[]{false,true})try(Workbook workbook=modern?new XSSFWorkbook():new HSSFWorkbook()) {
            Sheet sheet=workbook.createSheet("Dataset");int[] input={42,-5,18,0,64,18};for(int i=0;i<input.length;i++)sheet.createRow(i).createCell(0).setCellValue(input[i]);
            try(var out=Files.newOutputStream(dir.resolve(modern?"sample.xlsx":"sample.xls"))){workbook.write(out);}
        }
    }
}
