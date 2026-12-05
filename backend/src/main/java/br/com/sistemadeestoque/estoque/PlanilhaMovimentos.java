package br.com.sistemadeestoque.estoque;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.zip.*;

final class PlanilhaMovimentos {
    private PlanilhaMovimentos(){}
    private static final String NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String XML="<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>";
    private static String escape(String texto){
        var b=new StringBuilder();
        texto.codePoints().filter(c->c==9||c==10||c==13||(c>=32&&c<=0xD7FF)||(c>=0xE000&&c<=0xFFFD)||(c>=0x10000&&c<=0x10FFFF)).forEach(b::appendCodePoint);
        // Evita interpretação de sequências de escape próprias do Excel.
        return b.toString().replaceAll("(?i)_x([0-9a-f]{4})_","_x005F_x$1_").replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    private static void txt(StringBuilder b,String ref,int estilo,String texto){
        b.append("<c r=\"").append(ref).append("\" s=\"").append(estilo).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(escape(texto)).append("</t></is></c>");
    }
    private static void numero(StringBuilder b,String ref,int estilo,Number valor){
        b.append("<c r=\"").append(ref).append("\" s=\"").append(estilo).append("\"><v>").append(valor).append("</v></c>");
    }
    private static double data(String v){
        var local=OffsetDateTime.parse(v).toLocalDateTime();
        return ChronoUnit.DAYS.between(LocalDate.of(1899,12,30),local.toLocalDate())+local.toLocalTime().toSecondOfDay()/86400.0;
    }
    static byte[] gerar(List<RelatoriosServico.Linha> linhas,RelatoriosServico.Filtro f){
        try(var bytes=new ByteArrayOutputStream();var zip=new ZipOutputStream(bytes,StandardCharsets.UTF_8)){
            entrada(zip,"[Content_Types].xml",XML+"""
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>
                """);
            entrada(zip,"_rels/.rels",XML+"<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\""+REL+"/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>");
            entrada(zip,"xl/workbook.xml",XML+"<workbook xmlns=\""+NS+"\" xmlns:r=\""+REL+"\"><sheets><sheet name=\"Movimentações\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>");
            entrada(zip,"xl/_rels/workbook.xml.rels",XML+"<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\""+REL+"/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\""+REL+"/styles\" Target=\"styles.xml\"/></Relationships>");
            entrada(zip,"xl/styles.xml",XML+"""
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                <numFmts count="1"><numFmt numFmtId="164" formatCode="dd/mm/yyyy hh:mm:ss"/></numFmts>
                <fonts count="3"><font><sz val="11"/><color rgb="FF183A35"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font><font><b/><sz val="17"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts>
                <fills count="5"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF142C30"/><bgColor indexed="64"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FF126B60"/><bgColor indexed="64"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF0F6F3"/><bgColor indexed="64"/></patternFill></fill></fills>
                <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
                <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
                <cellXfs count="8"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="0" fontId="2" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/><xf numFmtId="0" fontId="0" fillId="4" borderId="0" xfId="0" applyFill="1"/><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/><xf numFmtId="164" fontId="0" fillId="4" borderId="0" xfId="0" applyNumberFormat="1" applyFill="1"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf><xf numFmtId="0" fontId="0" fillId="4" borderId="0" xfId="0" applyFill="1" applyAlignment="1"><alignment vertical="top" wrapText="1"/></xf></cellXfs>
                <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>
                """);
            int fim=4+linhas.size();
            var b=new StringBuilder(XML+"<worksheet xmlns=\""+NS+"\"><dimension ref=\"A1:J"+fim+"\"/><sheetViews><sheetView workbookViewId=\"0\" showGridLines=\"0\"><pane ySplit=\"4\" topLeftCell=\"A5\" activePane=\"bottomLeft\" state=\"frozen\"/><selection pane=\"bottomLeft\" activeCell=\"A5\" sqref=\"A5\"/></sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"18\"/><cols>");
            int[] larguras={10,24,20,36,24,15,18,18,28,64};
            for(int i=0;i<larguras.length;i++)b.append("<col min=\"").append(i+1).append("\" max=\"").append(i+1).append("\" width=\"").append(larguras[i]).append("\" customWidth=\"1\"/>");
            b.append("</cols><sheetData><row r=\"1\" ht=\"30\" customHeight=\"1\">");txt(b,"A1",2,"SISTEMA DE ESTOQUE | Relatório de movimentações");b.append("</row><row r=\"2\">");
            txt(b,"A2",0,"Período: "+f.inicio().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))+" a "+f.fim().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))+" | "+linhas.size()+(linhas.size()==1?" registro":" registros")+" | Horário de Brasília");
            b.append("</row><row r=\"3\">");txt(b,"A3",0,"Produto: "+(f.produto()==null?"Todos":"ID "+f.produto())+" | Tipo: "+(f.tipo()==null?"Todos":RelatoriosServico.rotuloTipo(f.tipo().name())));b.append("</row><row r=\"4\" ht=\"24\" customHeight=\"1\">");
            String[] titulos={"ID","Data e hora","SKU","Produto","Tipo","Quantidade","Saldo anterior","Saldo posterior","Autor","Justificativa"};
            for(int i=0;i<titulos.length;i++)txt(b,Character.toString('A'+i)+"4",1,titulos[i]);
            b.append("</row>");
            int n=5;
            for(var l:linhas){
                int estilo=n%2==0?3:0;int wrap=estilo==3?7:6;
                b.append("<row r=\"").append(n).append("\">");
                txt(b,"A"+n,estilo,Long.toString(l.id()));numero(b,"B"+n,estilo==3?5:4,data(l.data()));txt(b,"C"+n,estilo,l.sku());txt(b,"D"+n,wrap,l.produto());txt(b,"E"+n,estilo,RelatoriosServico.rotuloTipo(l.tipo()));numero(b,"F"+n,estilo,l.quantidade());numero(b,"G"+n,estilo,l.anterior());numero(b,"H"+n,estilo,l.posterior());txt(b,"I"+n,wrap,l.autor());txt(b,"J"+n,wrap,l.justificativa());b.append("</row>");n++;
            }
            b.append("</sheetData><autoFilter ref=\"A4:J").append(fim).append("\"/><mergeCells count=\"3\"><mergeCell ref=\"A1:J1\"/><mergeCell ref=\"A2:J2\"/><mergeCell ref=\"A3:J3\"/></mergeCells></worksheet>");
            entrada(zip,"xl/worksheets/sheet1.xml",b.toString());
            zip.finish();return bytes.toByteArray();
        }catch(IOException ex){throw new UncheckedIOException(ex);}
    }
    private static void entrada(ZipOutputStream zip,String nome,String texto)throws IOException{
        zip.putNextEntry(new ZipEntry(nome));zip.write(texto.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
    }
}
