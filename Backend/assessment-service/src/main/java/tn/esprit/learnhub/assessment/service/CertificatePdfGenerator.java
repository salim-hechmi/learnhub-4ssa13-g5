package tn.esprit.learnhub.assessment.service;

import com.lowagie.text.Anchor;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.assessment.domain.Certificate;

@Component
public class CertificatePdfGenerator {

    private static final Color BLUE = new Color(37, 99, 235);
    private static final Color DARK = new Color(15, 23, 42);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH).withZone(ZoneId.of("Africa/Tunis"));

    private final String verifyUrl;

    public CertificatePdfGenerator(@Value("${learnhub.certificate.verify-url}") String verifyUrl) {
        this.verifyUrl = verifyUrl;
    }

    public byte[] generate(Certificate c) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 60, 60, 70, 50);
        PdfWriter writer = PdfWriter.getInstance(document, out);
        document.addTitle("Certificat " + c.getCode());
        document.open();

        Rectangle page = document.getPageSize();
        Rectangle border = new Rectangle(28, 28, page.getWidth() - 28, page.getHeight() - 28);
        border.setBorder(Rectangle.BOX);
        border.setBorderWidth(3);
        border.setBorderColor(BLUE);
        writer.getDirectContent().rectangle(border);

        add(document, "LearnHub", Font.BOLD, 20, BLUE, 24);
        add(document, "Certificat de r\u00e9ussite", Font.BOLD, 34, DARK, 30);
        add(document, "d\u00e9cern\u00e9 \u00e0", Font.NORMAL, 14, DARK, 10);
        add(document, c.getStudentName(), Font.BOLD, 28, DARK, 18);
        add(document, "pour avoir r\u00e9ussi l'\u00e9valuation", Font.NORMAL, 14, DARK, 8);
        add(document, c.getQuizTitle(), Font.BOLD, 20, BLUE, 14);
        add(document, "Score : " + c.getScore() + " %   |   D\u00e9livr\u00e9 le " + DATE.format(c.getIssuedAt()), Font.NORMAL, 14, DARK, 44);
        add(document, "Code de v\u00e9rification : " + c.getCode(), Font.BOLD, 13, DARK, 4);
        Anchor link = new Anchor(verifyUrl + c.getCode(), new Font(Font.HELVETICA, 11, Font.UNDERLINE, BLUE));
        link.setReference(verifyUrl + c.getCode());
        Paragraph paragraph = new Paragraph(link);
        paragraph.setAlignment(Element.ALIGN_CENTER);
        document.add(paragraph);

        document.close();
        return out.toByteArray();
    }

    private static void add(Document document, String text, int style, float size, Color color, float after) {
        Paragraph paragraph = new Paragraph(text, new Font(Font.HELVETICA, size, style, color));
        paragraph.setLeading(size * 1.25f);
        paragraph.setAlignment(Element.ALIGN_CENTER);
        paragraph.setSpacingAfter(after);
        document.add(paragraph);
    }
}
