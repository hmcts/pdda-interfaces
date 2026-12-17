package uk.gov.hmcts.pdda.business.services.pdda;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uk.gov.hmcts.DummyCourtUtil;
import uk.gov.hmcts.DummyCourtelUtil;
import uk.gov.hmcts.DummyFormattingUtil;
import uk.gov.hmcts.DummyServicesUtil;
import uk.gov.hmcts.pdda.business.entities.xhbclob.XhbClobDao;
import uk.gov.hmcts.pdda.business.entities.xhbclob.XhbClobRepository;
import uk.gov.hmcts.pdda.business.entities.xhbconfigprop.XhbConfigPropDao;
import uk.gov.hmcts.pdda.business.entities.xhbconfigprop.XhbConfigPropRepository;
import uk.gov.hmcts.pdda.business.entities.xhbcourt.XhbCourtDao;
import uk.gov.hmcts.pdda.business.entities.xhbcourt.XhbCourtRepository;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.CourtelJson;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.XhbCourtelListDao;
import uk.gov.hmcts.pdda.business.entities.xhbxmldocument.XhbXmlDocumentDao;
import uk.gov.hmcts.pdda.business.entities.xhbxmldocument.XhbXmlDocumentRepository;
import uk.gov.hmcts.pdda.business.services.pdda.cath.CathOAuth2Helper;
import uk.gov.hmcts.pdda.business.services.pdda.cath.CathUtils;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.xml.transform.TransformerException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**

 * Title: CathHelperTest Test.


 * Description:


 * Copyright: Copyright (c) 2024


 * Company: CGI

 * @author Mark Harris
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@SuppressWarnings({"PMD"})
class CathHelperTest {

    private static final String EMPTY_STRING = "";
    private static final String EQUALS = "Result is not equal";
    private static final String NOTNULL = "Result is null";
    private static final String TRUE = "Result is False";
    private static final String CATH = "CATH";
    private static final String CATH_AI = "CATH AI";

    @Mock
    private BlobHelper mockBlobHelper;

    @Mock
    private CathOAuth2Helper mockCathOAuth2Helper;

    @Mock
    private EntityManager mockEntityManager;

    @Mock
    private XhbXmlDocumentRepository mockXhbXmlDocumentRepository;

    @Mock
    private XhbClobRepository mockXhbClobRepository;
    
    @Mock
    private XhbCourtRepository mockXhbCourtRepository;
    
    @Mock
    private XhbConfigPropRepository mockXhbConfigPropRepository;

    @Mock
    private HttpRequest mockHttpRequest;

    @Mock
    private HttpClient mockHttpClient;

    @Mock
    private HttpResponse<String> mockHttpResponse;

    @InjectMocks
    private CathHelper classUnderTest;

    @BeforeEach
    void setUp() {
        Mockito.mockStatic(CathUtils.class);
        Mockito.mockStatic(HttpClient.class);

        XhbConfigPropDao cathAiSwitcher =
            DummyServicesUtil.getXhbConfigPropDao("CATH_AI_SWITCHER", "0");
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbClobRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbCourtRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbConfigPropRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        Mockito.when(mockXhbConfigPropRepository.findByPropertyNameSafe("CATH_AI_SWITCHER"))
            .thenReturn(List.of(cathAiSwitcher));
        Mockito.when(mockXhbXmlDocumentRepository.update(Mockito.any(XhbXmlDocumentDao.class)))
            .thenAnswer(invocation -> Optional.of(invocation.getArgument(0)));

        classUnderTest = new CathHelper(mockCathOAuth2Helper, mockEntityManager,
            mockXhbXmlDocumentRepository, mockXhbClobRepository, mockXhbCourtRepository,
            mockXhbConfigPropRepository);
    }

    @AfterEach
    void tearDown() {
        // Test default constructor
        classUnderTest =
            new CathHelper(mockEntityManager, mockXhbXmlDocumentRepository, 
                mockXhbClobRepository, mockXhbCourtRepository, mockXhbConfigPropRepository);
        // Clear down statics
        Mockito.clearAllCaches();
    }

    @Test
    void testGenerateJsonString() {
        // Setup
        XhbCourtelListDao xhbCourtelListDao = DummyCourtelUtil.getXhbCourtelListDao();
        CourtelJson courtelJson = DummyCourtelUtil.getListJson();
        // Run
        String result = classUnderTest.generateJsonString(xhbCourtelListDao, courtelJson);
        assertNotNull(result, NOTNULL);
    }

    @SuppressWarnings("unchecked")
    @Test
    void testSend() {
        boolean result = false;
        try {
            // Setup
            CourtelJson json = DummyCourtelUtil.getListJson();
            String uri = "uri";
            // Expects
            Mockito.when(mockCathOAuth2Helper.getAccessToken()).thenReturn("accessToken");
            Mockito.when(CathUtils.isApimEnabled()).thenReturn(true);
            Mockito.when(CathUtils.getApimUri(CATH)).thenReturn(uri);
            Mockito.when(CathUtils.getListHttpPostRequest(uri, json)).thenReturn(mockHttpRequest);

            // Expects - HttpClient.newHttpClient()
            Mockito.when(HttpClient.newHttpClient()).thenReturn(mockHttpClient);
            Mockito.when(mockHttpClient.send(Mockito.isA(HttpRequest.class),
                Mockito.isA(BodyHandlers.ofString().getClass()))).thenReturn(mockHttpResponse);
            Mockito.when(mockHttpResponse.statusCode()).thenReturn(200);
            Mockito.when(mockHttpResponse.body()).thenReturn("Body");

            // Run
            XhbXmlDocumentDao document = new XhbXmlDocumentDao();
            document.setEndpoint(CATH);
            classUnderTest.send(json, document);
            result = true;
        } catch (Exception exception) {
            fail(exception.getMessage());
        }
        // Checks
        assertTrue(result, TRUE);
    }

    @Test
    void testGetTokenEmpty() {
        Mockito.when(CathUtils.isApimEnabled()).thenReturn(false);
        // Run
        String result = classUnderTest.getToken();
        // Checks
        assertEquals(EMPTY_STRING, result, EQUALS);
    }

    @Test
    void testProcessDocuments() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        Mockito.when(mockXhbXmlDocumentRepository.findJsonDocumentsSafe("ND"))
            .thenReturn(xhbXmlDocumentDaoList);
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        boolean result = true;
        // Run
        classUnderTest.processDocuments();
        
        assertTrue(result, TRUE);
    }

    @Test
    void testProcessFailedDocuments() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        Mockito.when(mockXhbXmlDocumentRepository.findJsonDocumentsSafe("F1"))
            .thenReturn(xhbXmlDocumentDaoList);
        Mockito.when(mockXhbXmlDocumentRepository.findJsonDocumentsSafe("F2"))
            .thenReturn(xhbXmlDocumentDaoList);
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        boolean result = true;
        // Run
        classUnderTest.processFailedDocuments();
        
        assertTrue(result, TRUE);
    }

    @Test
    void testUpdateAndSendWebPageSuccess() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDao.setDocumentType("IWP");
        xhbXmlDocumentDao.setDocumentTitle("WebPage_457_20251217132012_en (manchestercrownsquare)");
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        
        String htmlString = 
            """
            <div id="content-column">
            <h1>Daily Court Status</h1>
            <h2>Bristol Crown Court</h2>
            <p>Friday 12 December 2025 10:52</p>
            </div>
            """;
        
        XhbClobDao xhbClobDao = DummyFormattingUtil.getXhbClobDao(1L, htmlString);
        
        // Ensure the entity managers are set
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbClobRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbCourtRepository.getEntityManager()).thenReturn(mockEntityManager);
        
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        // Update status
        Mockito.when(mockXhbXmlDocumentRepository.update(xhbXmlDocumentDao))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        Mockito.when(mockXhbClobRepository.findByIdSafe(Mockito.isA(Long.class)))
            .thenReturn(Optional.of(xhbClobDao));
        
        XhbCourtDao xhbCourtDao = DummyCourtUtil.getXhbCourtDao(81, "Court");
        xhbCourtDao.setCourtName("MANCHESTER");
        Mockito.when(mockXhbCourtRepository.findByIdSafe(xhbXmlDocumentDao.getCourtId()))
            .thenReturn(Optional.of(xhbCourtDao));
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        boolean result = true;
        // Run
        classUnderTest.updateAndSend(xhbXmlDocumentDaoList, "F1");
        
        assertTrue(result, TRUE);
    }
    
    @Test
    void testUpdateAndSendWebPageTitleAndSatelliteCreation() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDao.setDocumentType("IWP");
        xhbXmlDocumentDao.setDocumentTitle("PDDA_XWP_171911_1_453_20251211101501");
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        
        // Ensure the entity managers are set
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbCourtRepository.getEntityManager()).thenReturn(mockEntityManager);
        
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        // Refresh document
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        // Update status and document title
        Mockito.when(mockXhbXmlDocumentRepository.update(xhbXmlDocumentDao))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        XhbCourtDao xhbCourtDao = DummyCourtUtil.getXhbCourtDao(81, "Court");
        xhbCourtDao.setCourtName("EXETER");
        Mockito.when(mockXhbCourtRepository.findByIdSafe(xhbXmlDocumentDao.getCourtId()))
            .thenReturn(Optional.of(xhbCourtDao));
        
        boolean result = true;
        // Run
        classUnderTest.updateAndSend(xhbXmlDocumentDaoList, "F1");
        
        assertTrue(result, TRUE);
    }
    
    @Test
    void testUpdateAndSendListSuccess() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDao.setDocumentType("JSN");
        xhbXmlDocumentDao.setDocumentTitle("Daily List DRAFT v1");
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        String jsonString = 
            """
            {
                "DailyList": {
                    "ListHeader": {
                        "EndDate": "2025-12-06",
                        "StartDate": "2025-12-05"
                    }
                }
            }
            """;
        XhbClobDao xhbClobDao = DummyFormattingUtil.getXhbClobDao(1L, jsonString);
        XhbCourtDao xhbCourtDao = DummyCourtUtil.getXhbCourtDao(81, "Court");
        
        // Ensure the entity managers are set
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbClobRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbCourtRepository.getEntityManager()).thenReturn(mockEntityManager);
        
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        // Update status
        Mockito.when(mockXhbXmlDocumentRepository.update(xhbXmlDocumentDao))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        Mockito.when(mockXhbClobRepository.findByIdSafe(Mockito.isA(Long.class)))
            .thenReturn(Optional.of(xhbClobDao));
        Mockito.when(mockXhbCourtRepository.findByIdSafe(xhbXmlDocumentDao.getCourtId()))
            .thenReturn(Optional.of(xhbCourtDao));
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        boolean result = true;
        // Run
        classUnderTest.updateAndSend(xhbXmlDocumentDaoList, "F1");
        
        assertTrue(result, TRUE);
    }
    
    @Test
    void testUpdateAndSendAdvanceListWording() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDao.setDocumentType("JSN");
        xhbXmlDocumentDao.setDocumentTitle("Warned List DRAFT v1");
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        String jsonString = 
            """
            {
                "WarnedList": {
                    "ListHeader": {
                        "EndDate": "2025-12-06",
                        "StartDate": "2025-12-05"
                    }
                }
            }
            """;
        XhbClobDao xhbClobDao = DummyFormattingUtil.getXhbClobDao(1L, jsonString);
        XhbCourtDao xhbCourtDao = DummyCourtUtil.getXhbCourtDao(81, "Court");
        XhbConfigPropDao xhbConfigPropDao = 
            DummyServicesUtil.getXhbConfigPropDao("USING_ADVANCE_LIST_WORDING", "1");
        
        // Ensure the entity managers are set
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbClobRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbCourtRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbConfigPropRepository.getEntityManager()).thenReturn(mockEntityManager);
        
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        // Update status
        Mockito.when(mockXhbXmlDocumentRepository.update(xhbXmlDocumentDao))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        Mockito.when(mockXhbClobRepository.findByIdSafe(Mockito.isA(Long.class)))
            .thenReturn(Optional.of(xhbClobDao));
        Mockito.when(mockXhbCourtRepository.findByIdSafe(xhbXmlDocumentDao.getCourtId()))
            .thenReturn(Optional.of(xhbCourtDao));
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        Mockito.when(mockXhbConfigPropRepository.findByPropertyNameSafe("USE_ADVANCE_LIST_WORDING"))
            .thenReturn(List.of(xhbConfigPropDao));
        
        boolean result = true;
        // Run
        classUnderTest.updateAndSend(xhbXmlDocumentDaoList, "F1");
        
        assertTrue(result, TRUE);
    }
    
    @Test
    void testUpdateAndSendWebPageWelsh() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDao.setDocumentType("IWP");
        xhbXmlDocumentDao.setDocumentTitle("WebPage_457_20251219101501_cy");
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        XhbClobDao xhbClobDao = DummyFormattingUtil.getXhbClobDao(1L,
            "<courtname>Bristol Crown Court</courtname>");
        XhbCourtDao xhbCourtDao = DummyCourtUtil.getXhbCourtDao(81, "Court");
        
        // Ensure the entity managers are set
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbClobRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbCourtRepository.getEntityManager()).thenReturn(mockEntityManager);
        
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        // Update status
        Mockito.when(mockXhbXmlDocumentRepository.update(xhbXmlDocumentDao))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        Mockito.when(mockXhbClobRepository.findByIdSafe(Mockito.isA(Long.class)))
            .thenReturn(Optional.of(xhbClobDao));
        Mockito.when(mockXhbCourtRepository.findByIdSafe(xhbXmlDocumentDao.getCourtId()))
            .thenReturn(Optional.of(xhbCourtDao));
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        boolean result = true;
        // Run
        classUnderTest.updateAndSend(xhbXmlDocumentDaoList, "F1");
        
        assertTrue(result, TRUE);
    }
    
    @Test
    void testUpdateAndSendFail() throws TransformerException, IOException {
        // Setup
        List<XhbXmlDocumentDao> xhbXmlDocumentDaoList = new ArrayList<>();
        XhbXmlDocumentDao xhbXmlDocumentDao = DummyFormattingUtil.getXhbXmlDocumentDao();
        xhbXmlDocumentDao.setEndpoint(EMPTY_STRING);
        xhbXmlDocumentDaoList.add(xhbXmlDocumentDao);
        
        // Ensure the entity managers are set
        Mockito.when(mockXhbXmlDocumentRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockXhbClobRepository.getEntityManager()).thenReturn(mockEntityManager);
        Mockito.when(mockEntityManager.isOpen()).thenReturn(true);
        
        // Update status
        Mockito.when(mockXhbXmlDocumentRepository.update(xhbXmlDocumentDao))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        Mockito.when(mockXhbClobRepository.findByIdSafe(Mockito.anyLong()))
            .thenReturn(Optional.empty());
        
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(Mockito.isA(Integer.class)))
            .thenReturn(Optional.of(xhbXmlDocumentDao));
        
        boolean result = true;
        // Run
        classUnderTest.updateAndSend(xhbXmlDocumentDaoList, "F1");
        
        assertTrue(result, TRUE);
        assertEquals(CATH, xhbXmlDocumentDao.getEndpoint(), EQUALS);
    }

    @Test
    void testInitialiseEndpointCathAi() throws TransformerException, IOException {
        XhbXmlDocumentDao document = DummyFormattingUtil.getXhbXmlDocumentDao();
        setCathAiSwitcher("1");
        setupEndpointTest(document);

        classUnderTest.updateAndSend(List.of(document), "F1");

        assertEquals(CATH_AI, document.getEndpoint(), EQUALS);
        Mockito.verify(mockXhbXmlDocumentRepository, Mockito.never())
            .save(Mockito.any(XhbXmlDocumentDao.class));
    }

    @Test
    void testInitialiseEndpointBothCreatesCathAiCopy() throws TransformerException, IOException {
        XhbXmlDocumentDao document = DummyFormattingUtil.getXhbXmlDocumentDao();
        setCathAiSwitcher("2");
        setupEndpointTest(document);
        ArgumentCaptor<XhbXmlDocumentDao> documentCaptor =
            ArgumentCaptor.forClass(XhbXmlDocumentDao.class);

        classUnderTest.updateAndSend(List.of(document), "F1");

        Mockito.verify(mockXhbXmlDocumentRepository).save(documentCaptor.capture());
        XhbXmlDocumentDao cathAiCopy = documentCaptor.getValue();
        assertNotSame(document, cathAiCopy);
        assertNull(cathAiCopy.getXmlDocumentId());
        assertEquals(document.getDateCreated(), cathAiCopy.getDateCreated(), EQUALS);
        assertEquals(document.getDocumentTitle(), cathAiCopy.getDocumentTitle(), EQUALS);
        assertEquals(document.getXmlDocumentClobId(), cathAiCopy.getXmlDocumentClobId(), EQUALS);
        assertEquals("ND", cathAiCopy.getStatus(), EQUALS);
        assertEquals(document.getDocumentType(), cathAiCopy.getDocumentType(), EQUALS);
        assertEquals(document.getExpiryDate(), cathAiCopy.getExpiryDate(), EQUALS);
        assertEquals(document.getCourtId(), cathAiCopy.getCourtId(), EQUALS);
        assertEquals(CATH_AI, cathAiCopy.getEndpoint(), EQUALS);
        assertEquals(CATH, document.getEndpoint(), EQUALS);
    }

    @Test
    void testInitialiseEndpointAlreadySet() throws TransformerException, IOException {
        XhbXmlDocumentDao document = DummyFormattingUtil.getXhbXmlDocumentDao();
        document.setDocumentType("IWP");
        document.setDocumentTitle("WebPage_457_20251217132012_en (manchestercrownsquare)");
        document.setEndpoint(CATH_AI);
        setCathAiSwitcher("2");
        setupEndpointTest(document);

        classUnderTest.updateAndSend(List.of(document), "F1");

        assertEquals(CATH_AI, document.getEndpoint(), EQUALS);
        Mockito.verify(mockXhbXmlDocumentRepository, Mockito.never())
            .save(Mockito.any(XhbXmlDocumentDao.class));
    }

    @Test
    void testInitialiseEndpointInvalidSwitcherLeavesEndpointUnset()
        throws TransformerException, IOException {
        XhbXmlDocumentDao document = DummyFormattingUtil.getXhbXmlDocumentDao();
        setCathAiSwitcher("3");
        setupEndpointTest(document);

        classUnderTest.updateAndSend(List.of(document), "F1");

        assertNull(document.getEndpoint());
        Mockito.verify(mockXhbXmlDocumentRepository, Mockito.never())
            .save(Mockito.any(XhbXmlDocumentDao.class));
    }

    private void setCathAiSwitcher(String value) {
        XhbConfigPropDao cathAiSwitcher =
            DummyServicesUtil.getXhbConfigPropDao("CATH_AI_SWITCHER", value);
        Mockito.when(mockXhbConfigPropRepository.findByPropertyNameSafe("CATH_AI_SWITCHER"))
            .thenReturn(List.of(cathAiSwitcher));
    }

    private void setupEndpointTest(XhbXmlDocumentDao document) {
        Mockito.when(mockXhbXmlDocumentRepository.findByIdSafe(document.getXmlDocumentId()))
            .thenReturn(Optional.of(document));
        Mockito.when(mockXhbClobRepository.findByIdSafe(document.getXmlDocumentClobId()))
            .thenReturn(Optional.empty());
    }
}
