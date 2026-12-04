package studio.algo.dataset;

import org.apache.poi.ss.usermodel.*;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class DatasetService {
    public static final int MAX_SIZE=80, LIMIT=1_000_000;
    public int number(String text) {
        try {
            int n=Integer.parseInt(text.trim());
            if(n < -LIMIT || n > LIMIT) throw new NumberFormatException();
            return n;
        } catch(Exception ex) {throw new IllegalArgumentException("Use whole numbers between −1,000,000 and 1,000,000.");}
    }
    public int[] manual(String text) {
        if(text==null || text.isBlank()) throw new IllegalArgumentException("Enter at least one number.");
        if(text.length()>2000) throw new IllegalArgumentException("The dataset text is too long.");
        String[] tokens=text.split(",",-1);validateSize(tokens.length);int[] data=new int[tokens.length];
        for(int i=0;i<tokens.length;i++) data[i]=number(tokens[i]);return data;
    }
    public int[] random(int size,int min,int max) {
        validateSize(size);if(min>max) throw new IllegalArgumentException("Minimum must be less than or equal to maximum.");
        if(min < -LIMIT || max > LIMIT) throw new IllegalArgumentException("Range must stay between −1,000,000 and 1,000,000.");
        int[] data=new int[size];for(int i=0;i<size;i++) data[i]=ThreadLocalRandom.current().nextInt(min,max+1);return data;
    }
    public int[] excel(InputStream input,String filename) {
        if(filename==null || !(filename.toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx") || filename.toLowerCase(java.util.Locale.ROOT).endsWith(".xls")))
            throw new IllegalArgumentException("Upload an .xls or .xlsx workbook.");
        try(Workbook book=WorkbookFactory.create(input)) {
            if(book.getNumberOfSheets()==0) throw new IllegalArgumentException("The workbook has no worksheets.");
            List<Integer> numbers=new ArrayList<>();
            for(Row row:book.getSheetAt(0)) for(Cell cell:row) {
                if(cell.getCellType()==CellType.BLANK) continue;
                if(cell.getCellType()!=CellType.NUMERIC || DateUtil.isCellDateFormatted(cell))
                    throw new IllegalArgumentException("Cell " + cell.getAddress() + ": use numeric cells only, without headers, dates, or formulas.");
                double v=cell.getNumericCellValue();
                if(!Double.isFinite(v) || v!=Math.rint(v) || Math.abs(v)>LIMIT)
                    throw new IllegalArgumentException("Cell " + cell.getAddress() + ": enter a whole number within the supported range.");
                numbers.add((int)v);validateSize(numbers.size());
            }
            validateSize(numbers.size());int[] result=new int[numbers.size()];for(int i=0;i<result.length;i++)result[i]=numbers.get(i);return result;
        } catch(IllegalArgumentException ex) {throw ex;} catch(Exception ex) {throw new IllegalArgumentException("Unable to read this workbook. Check that it is a valid, unencrypted Excel file.");}
        finally {
            // Servlet workers are pooled: release library caches before returning the thread.
            org.apache.poi.util.ThreadLocalUtil.clearAllThreadLocals();
            org.apache.xmlbeans.ThreadLocalUtil.clearAllThreadLocals();
        }
    }
    public static void validateSize(int n) {if(n<1 || n>MAX_SIZE) throw new IllegalArgumentException("Use 1–80 values. This limit keeps every operation available for smooth, reversible playback.");}
    public static boolean ascending(int[] a) {for(int i=1;i<a.length;i++)if(a[i]<a[i-1])return false;return true;}
}
