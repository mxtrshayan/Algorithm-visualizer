package studio.algo;

import org.junit.jupiter.api.Test;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import studio.algo.dataset.DatasetService;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class DatasetTest {
    private final DatasetService service=new DatasetService();
    @Test void validatesManualInput() {
        assertArrayEquals(new int[]{-2,0,1000000},service.manual(" -2, 0, 1000000 "));
        for(String bad:new String[]{"", " ", "1,", ",1", "1,,2", "1.5", "NaN", "1000001", "-1000001", "2147483648", "a,b"})assertThrows(IllegalArgumentException.class,()->service.manual(bad));
        assertThrows(IllegalArgumentException.class,()->service.manual(null));
        assertThrows(IllegalArgumentException.class,()->service.manual("1,".repeat(80)+"1"));
    }
    @Test void validatesRandomGenerationAndInclusiveBounds() {
        assertArrayEquals(new int[]{4,4,4},service.random(3,4,4));
        int[] values=service.random(80,-1000000,1000000);assertEquals(80,values.length);for(int x:values)assertTrue(x>=-1000000&&x<=1000000);
        assertThrows(IllegalArgumentException.class,()->service.random(0,0,1));assertThrows(IllegalArgumentException.class,()->service.random(81,0,1));assertThrows(IllegalArgumentException.class,()->service.random(3,5,1));
    }
    private byte[] bytes(Workbook workbook) throws IOException {try(workbook;ByteArrayOutputStream out=new ByteArrayOutputStream()){workbook.write(out);return out.toByteArray();}}
    @Test void readsBothExcelFormatsInRowMajorOrder() throws Exception {
        for(boolean modern:new boolean[]{false,true}) {
            Workbook workbook=modern?new XSSFWorkbook():new HSSFWorkbook();Sheet sheet=workbook.createSheet();Row first=sheet.createRow(0);first.createCell(0).setCellValue(12);first.createCell(1,CellType.BLANK);first.createCell(2).setCellValue(-8);sheet.createRow(2).createCell(0).setCellValue(0);workbook.createSheet().createRow(0).createCell(0).setCellValue(999);
            assertArrayEquals(new int[]{12,-8,0},service.excel(new ByteArrayInputStream(bytes(workbook)),modern?"input.xlsx":"input.xls"));
        }
    }
    @Test void rejectsNonNumericFormulaFractionalAndEmptyWorkbooks() throws Exception {
        for(String value:new String[]{"text","formula","fraction","empty","tooMany"}){
            Workbook book=new XSSFWorkbook();Sheet sheet=book.createSheet();Cell cell=sheet.createRow(0).createCell(0);
            switch(value){case "text"->cell.setCellValue("header");case "formula"->cell.setCellFormula("1+2");case "fraction"->cell.setCellValue(1.5);case "tooMany"->{for(int i=0;i<81;i++)sheet.createRow(i).createCell(0).setCellValue(i);}}
            byte[] content=bytes(book);assertThrows(IllegalArgumentException.class,()->service.excel(new ByteArrayInputStream(content),"test.xlsx"));
        }
        assertThrows(IllegalArgumentException.class,()->service.excel(new ByteArrayInputStream(new byte[]{1,2,3}),"bad.xlsx"));
        assertThrows(IllegalArgumentException.class,()->service.excel(new ByteArrayInputStream(new byte[]{}),"bad.csv"));
    }
}
