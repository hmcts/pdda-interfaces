package uk.gov.hmcts.pdda.business.services.pdda;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pdda.hb.jpa.RepositoryUtil;
import jakarta.persistence.EntityManager;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import uk.gov.hmcts.pdda.business.entities.xhbclob.XhbClobDao;
import uk.gov.hmcts.pdda.business.entities.xhbclob.XhbClobRepository;
import uk.gov.hmcts.pdda.business.entities.xhbconfigprop.XhbConfigPropRepository;
import uk.gov.hmcts.pdda.business.entities.xhbcourt.XhbCourtDao;
import uk.gov.hmcts.pdda.business.entities.xhbcourt.XhbCourtRepository;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.CourtelJson;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.Language;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.ListJson;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.ListType;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.WebPageJson;
import uk.gov.hmcts.pdda.business.entities.xhbcourtellist.XhbCourtelListDao;
import uk.gov.hmcts.pdda.business.entities.xhbxmldocument.XhbXmlDocumentDao;
import uk.gov.hmcts.pdda.business.entities.xhbxmldocument.XhbXmlDocumentRepository;
import uk.gov.hmcts.pdda.business.services.formatting.TransformerUtils;
import uk.gov.hmcts.pdda.business.services.pdda.cath.CathOAuth2Helper;
import uk.gov.hmcts.pdda.business.services.pdda.cath.CathUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.SignStyle;
import java.time.temporal.ChronoField;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.transform.Source;
import javax.xml.transform.Templates;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamSource;

/**

 * Title: CathHelper.


 * Description:


 * Copyright: Copyright (c) 2024


 * Company: CGI

 * @author Luke Gittins
 * @version 1.0
 */
@SuppressWarnings("PMD")
public class CathHelper {

    private static final Logger LOG = LoggerFactory.getLogger(CathHelper.class);
    private static final String EMPTY_STRING = "";
    private static final Boolean SUCCESS = true;
    private static final Boolean FAILED = false;
    private static final String NOT_PROCESSED_STATUS = "ND";
    private static final String IN_PROGRESS_STATUS = "IP";
    private static final String SUCCESSFUL_STATUS = "SC";
    private static final String FAILED_STATUS_ONE = "F1";
    private static final String FAILED_STATUS_TWO = "F2";
    private static final String FAILED_STATUS_THREE = "F3";
    private static final String EMPTY = "";
    private static final String USE_ADVANCE_LIST_WORDING = "USE_ADVANCE_LIST_WORDING";
    private static final String CATH_AI_SWITCHER = "CATH_AI_SWITCHER";
    private static final String CATH = "CATH";
    private static final String CATH_AI = "CATH AI";
    
    private static final Map<String, String> VALID_LISTS = Map.of(
        "Daily List", "DL",
        "Firm List", "FL",
        "Warned List", "WL"
    );
    private static final String[] ENGLISH_DAYS_OF_WEEK = {
        "Monday",
        "Tuesday",
        "Wednesday",
        "Thursday",
        "Friday",
        "Saturday",
        "Sunday"
    };
    private static final Map<String, String> WELSH_DAYS_OF_WEEK = Map.of(
        "Dydd Llun", "Monday",
        "Dydd Mawrth", "Tuesday",
        "Dydd Mercher", "Wednesday",
        "Dydd Iau", "Thursday",
        "Dydd Gwener", "Friday",
        "Dydd Sadwrn", "Saturday",
        "Dydd Sul", "Sunday"
    );
    private static final Map<String, String> WELSH_MONTHS = Map.ofEntries(
        Map.entry("Ionawr", "January"),
        Map.entry("Chwefror", "February"),
        Map.entry("Mawrth", "March"),
        Map.entry("Ebrill", "April"),
        Map.entry("Mai", "May"),
        Map.entry("Mehefin", "June"),
        Map.entry("Gorffennaf", "July"),
        Map.entry("Awst", "August"),
        Map.entry("Medi", "September"),
        Map.entry("Hydref", "October"),
        Map.entry("Tachwedd", "November"),
        Map.entry("Rhagfyr", "December")
    );
    
    private static final Map<String, String> WEBPAGE_DOCUMENT_COURT_NAMES = Map.ofEntries(
        Map.entry("central criminal court", "centralcriminalcourt"),
        Map.entry("chichester (closed court)", "chichester"),
        Map.entry("dorchester (closed court)", "dorchester"),
        Map.entry("great grimsby", "greatgrimsby"),
        Map.entry("hull", "kingston-upon-hull"),
        Map.entry("inner london", "innerlondon"),
        Map.entry("kingston -u- thames", "kingston-upon-thames"),
        Map.entry("manchester", "manchestercrownsquare"),
        Map.entry("manchester minshull street", "manchesterminshullst"),
        Map.entry("merthyr tydfil", "merthyrtydfil"),
        Map.entry("newcastle", "newcastle-upon-tyne"),
        Map.entry("newport", "newportiow"),
        Map.entry("st albans", "stalbans"),
        Map.entry("stoke on trent", "stoke-on-trent"),
        Map.entry("warrington (closed court)", "warrington"),
        Map.entry("wood green", "woodgreen")
    );
    
    // Main court format is the same as the mapping value if it has one above in WEBPAGE_DOCUMENT_COURT_NAMES
    private static final Map<String, List<String>> SATELLITE_COURTS = Map.ofEntries(
        Map.entry("exeter", Arrays.asList("barnstaple")),
        Map.entry("preston", Arrays.asList("barrow-in-furness", "lancaster")),
        Map.entry("ipswich", Arrays.asList("bury_st_edmunds")),
        Map.entry("mold", Arrays.asList("caernarfon")),
        Map.entry("swansea", Arrays.asList("carmarthen", "haverfordwest")),
        Map.entry("worcester", Arrays.asList("hereford")),
        Map.entry("norwich", Arrays.asList("kings_lynn")),
        Map.entry("cardiff", Arrays.asList("newport_crown_court"))
    );
    
    private final EntityManager entityManager;
    private XhbXmlDocumentRepository xhbXmlDocumentRepository;
    private XhbClobRepository xhbClobRepository;
    private XhbCourtRepository xhbCourtRepository;
    private XhbConfigPropRepository xhbConfigPropRepository;

    private CathOAuth2Helper cathOAuth2Helper;

    public CathHelper(EntityManager entityManager,
        XhbXmlDocumentRepository xhbXmlDocumentRepository,
        XhbClobRepository xhbClobRepository,
        XhbCourtRepository xhbCourtRepository,
        XhbConfigPropRepository xhbConfigPropRepository) {
        super();
        this.entityManager = entityManager;
        this.xhbXmlDocumentRepository = xhbXmlDocumentRepository;
        this.xhbClobRepository = xhbClobRepository;
        this.xhbCourtRepository = xhbCourtRepository;
        this.xhbConfigPropRepository = xhbConfigPropRepository;
    }

    // JUnit
    public CathHelper(CathOAuth2Helper cathOAuth2Helper, EntityManager entityManager,
        XhbXmlDocumentRepository xhbXmlDocumentRepository,
        XhbClobRepository xhbClobRepository,
        XhbCourtRepository xhbCourtRepository,
        XhbConfigPropRepository xhbConfigPropRepository) {
        this.cathOAuth2Helper = cathOAuth2Helper;
        this.entityManager = entityManager;
        this.xhbXmlDocumentRepository = xhbXmlDocumentRepository;
        this.xhbClobRepository = xhbClobRepository;
        this.xhbCourtRepository = xhbCourtRepository;
        this.xhbConfigPropRepository = xhbConfigPropRepository;
    }

    public String generateJsonString(XhbCourtelListDao xhbCourtelListDao, CourtelJson courtelJson) {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        try {
            courtelJson.setJson(mapper.writeValueAsString(xhbCourtelListDao));
            return courtelJson.getJson();
        } catch (JsonProcessingException e) {
            LOG.error("Error creating JSON string for court list");
        }
        return EMPTY_STRING;
    }

    public void send(CourtelJson courtelJson, XhbXmlDocumentDao document) {
        LOG.debug("send()");
        // Get the authentication token
        courtelJson.setToken(getToken());
        // Post the json to CaTH
        String errorMessage = postJsonToCath(courtelJson, document);
        if (!EMPTY_STRING.equals(errorMessage)) {
            LOG.error("Error sending JSON to CaTH");
            LOG.error("Error returned from CaTH");
        }
    }

    protected String getToken() {
        LOG.debug("getToken()");
        if (CathUtils.isApimEnabled()) {
            // Calling the CathOAuth2Helper to use the CaTH specific key vault values
            return getCathOAuth2Helper().getAccessToken();
        }
        return EMPTY_STRING;
    }

    @SuppressWarnings("squid:S2142")
    protected String postJsonToCath(CourtelJson courtelJson, XhbXmlDocumentDao document) {
        LOG.debug("postJsonToCath()");
        String cathUri = CathUtils.getApimUri(document.getEndpoint());
        LOG.debug("cathUri - {}", cathUri);
        
        // Generate the HttpRequest based on the type of Document
        HttpRequest httpRequest;
        if (courtelJson instanceof ListJson) {
            httpRequest = CathUtils.getListHttpPostRequest(cathUri, courtelJson);
        } else {
            httpRequest = CathUtils.getWebPageHttpPostRequest(cathUri, courtelJson);
        }
        
        try {
            HttpResponse<?> httpResponse =
                HttpClient.newHttpClient().send(httpRequest, BodyHandlers.ofString());
            Integer statusCode = httpResponse.statusCode();
            LOG.info("Response status code: {}", statusCode);
            String response = httpResponse.body().toString();
            LOG.debug("CaTH response received");
            // Update field with response
            updateDocumentHttpResponse(document, statusCode + " - " + response);
        } catch (IOException | InterruptedException | RuntimeException exception) {
            LOG.error("Error in postJsonToCath(): {}", exception.getMessage());
            return exception.getMessage();
        }
        return EMPTY_STRING;
    }
    
    protected void processDocuments() throws TransformerException, IOException {
        List<XhbXmlDocumentDao> documents = getDocuments(NOT_PROCESSED_STATUS);
        // Check if documents are null to prevent process from kicking off further
        if (!documents.isEmpty()) {
            LOG.info("Processing: {} new documents to send to CaTH", documents.size());
            updateAndSend(documents, FAILED_STATUS_ONE);
        }
    }

    protected void processFailedDocuments() throws TransformerException, IOException {
        List<XhbXmlDocumentDao> documents = getDocuments(FAILED_STATUS_ONE);
        // Check if F1 documents are null to prevent process from kicking off further
        if (!documents.isEmpty()) {
            LOG.info("Processing: {} F1 documents to send to CaTH", documents.size());
            updateAndSend(documents, FAILED_STATUS_TWO);
        }
        documents = getDocuments(FAILED_STATUS_TWO);
        // Check if F2 documents are null to prevent process from kicking off further
        if (!documents.isEmpty()) {
            LOG.info("Processing: {} F2 documents to send to CaTH", documents.size());
            updateAndSend(documents, FAILED_STATUS_THREE);
        }
    }

    public void updateAndSend(List<XhbXmlDocumentDao> documents, String failedStatus) 
        throws TransformerException, IOException {
        // Get the CaTH AI Switcher value
        int cathAiSwitcher = getCathAiSwitcher();
        for (XhbXmlDocumentDao document : documents) {
            updateDocumentStatus(document, IN_PROGRESS_STATUS);
            document = refreshDocument(document);
            if (document.getDocumentType().equals("IWP")) {
                // First check if this webpage has a title generated and possible satellite entries made
                if (checkWebpageAndCreateSatelliteCourtEntries(document)) {
                    // This document has been updated with a Webpage document name
                    // Along with possible satellite court entries
                    // Continue to the next document so this one is picked up in the next task
                    continue;
                }
                // CP Webpage & no endpoint assigned
                if (document.getDocumentTitle().contains("WebPage_") 
                    && (document.getEndpoint() == null || document.getEndpoint().isEmpty())) {
                    transformCpXmlWebPageIntoHtml(document);
                    document = refreshDocument(document);
                }
            }
            // Initialize the endpoint based on the CaTH switcher
            document = initialiseEndpoint(cathAiSwitcher, document);
            
            if (document.getEndpoint() != null) {
                if (Boolean.TRUE.equals(sendToCath(document))) {
                    LOG.info("Sent successfully");
                    document = refreshDocument(document);
                    updateDocumentStatus(document, SUCCESSFUL_STATUS);
                } else {
                    LOG.warn("Send failed");
                    document = refreshDocument(document);
                    updateDocumentStatus(document, failedStatus);
                }
            }
        }
    }

    private void updateDocumentStatus(XhbXmlDocumentDao document, String status) {
        document.setStatus(status);
        getXhbXmlDocumentRepository().update(document);
    }
    
    private void updateDocumentHttpResponse(XhbXmlDocumentDao document, String response) {
        document.setHttpRequestResponse(response);
        getXhbXmlDocumentRepository().update(document);
    }
    
    private XhbXmlDocumentDao refreshDocument(XhbXmlDocumentDao document) {
        Optional<XhbXmlDocumentDao> xhbXmlDocument =
            getXhbXmlDocumentRepository().findByIdSafe(document.getXmlDocumentId());
        if (xhbXmlDocument.isPresent()) {
            return xhbXmlDocument.get();
        }
        return null;
    }
    
    private List<XhbXmlDocumentDao> getDocuments(String status) {
        return getXhbXmlDocumentRepository().findJsonDocumentsSafe(status);
    }

    public Boolean sendToCath(XhbXmlDocumentDao document) {
        LOG.debug("sendToCath()");
        String clobData = getDocumentClob(document);
        if (clobData != null && !"".equals(clobData)) {
            LOG.debug("Sending document to CaTH");
            // Generate the CourtelJson object from the document type
            CourtelJson courtelJson = getJsonObjectByDocType(document);
            document = refreshDocument(document);
            // If the courtelJson has been made, set the clob data and send it to CaTH
            if (courtelJson != null) {
                courtelJson.setJson(clobData);
                send(courtelJson, document);
                return SUCCESS;
            }
        }
        return FAILED;
    }

    private String getDocumentClob(XhbXmlDocumentDao document) {
        Optional<XhbClobDao> xhbClobDao =
            getXhbClobRepository().findByIdSafe(document.getXmlDocumentClobId());
        if (xhbClobDao.isPresent()) {
            return xhbClobDao.get().getClobData();
        }
        return null;
    }
    
    
    protected CourtelJson getJsonObjectByDocType(XhbXmlDocumentDao xhbXmlDocumentDao) {
        Optional<XhbCourtDao> xhbCourtDao =
            getXhbCourtRepository().findByIdSafe(xhbXmlDocumentDao.getCourtId());
        if (xhbCourtDao.isEmpty()) {
            LOG.debug("No XhbCourtDao found for id {}", xhbXmlDocumentDao.getCourtId());
            return null;
        }
        
        // Check Document Type and create appropriate object
        String listType = checkForListDocument(xhbXmlDocumentDao);
        
        if (EMPTY.equals(listType)) {
            return populateJsonObject(new WebPageJson(), xhbXmlDocumentDao,
                xhbCourtDao.get(), listType);
        } else {
            return populateJsonObject(new ListJson(), xhbXmlDocumentDao, xhbCourtDao.get(), listType);
        }
    }

    private String checkForListDocument(XhbXmlDocumentDao xhbXmlDocumentDao) {
        for (Map.Entry<String, String> listName : VALID_LISTS.entrySet()) {
            if (xhbXmlDocumentDao.getDocumentTitle().contains(listName.getKey())) {
                // Check for Warned List and if header needs to be set as an Advanced List
                if (listName.getKey().equals("Warned List")) {
                    Integer useAdvanceListWording = Integer.parseInt(getXhbConfigPropRepository()
                        .findByPropertyNameSafe(USE_ADVANCE_LIST_WORDING).get(0).getPropertyValue());
                    if (useAdvanceListWording == 1) {
                        return "AL";
                    }
                }
                // Returned mapped list type
                return listName.getValue();
            }
        }
        return "";
    }
    
    private CourtelJson populateJsonObject(CourtelJson jsonObject,
        XhbXmlDocumentDao xhbXmlDocumentDao, XhbCourtDao xhbCourtDao, String listType) {
        
        LOG.info("Populating JSON object");
        // Populate type specific fields
        if (jsonObject instanceof ListJson listJson) {
            listJson.setListType(ListType.fromString(listType));
            // Get date from json clob for lists
            LocalDate startDateTime = 
                getListDateFromClob(xhbXmlDocumentDao.getXmlDocumentClobId(), listType, "StartDate");
            jsonObject.setContentDate(startDateTime.atStartOfDay(ZoneOffset.UTC));
            LocalDate endDateTime = 
                getListDateFromClob(xhbXmlDocumentDao.getXmlDocumentClobId(), listType, "EndDate");
            jsonObject.setEndDate(endDateTime.atTime(23, 59).atZone(ZoneOffset.UTC));
            
            // Set the Daily Lists to public
            if (listType.equals("DL")) {
                listJson.setSensitivity("PUBLIC");
            }
            
        } else {
            // Get end date from html clob for web pages
            LocalDate dateTime = getHtmlWebPageDateFromClob(xhbXmlDocumentDao.getXmlDocumentClobId(),
                xhbXmlDocumentDao.getDocumentTitle());
            jsonObject.setContentDate(dateTime.atStartOfDay(ZoneOffset.UTC));
            jsonObject.setEndDate(dateTime.atTime(23, 59).atZone(ZoneOffset.UTC));
        }
        
        // Populate the language based on web page contents, therefore cp and xhibit web pages are handled the same
        if (xhbXmlDocumentDao.getDocumentType().equals("IWP")) {
            jsonObject.setLanguage(getLanguageFromWebPageContent(xhbXmlDocumentDao.getXmlDocumentClobId()));
            // First append the rest of the Webpage name now that we know the language
            updateWebPageDocumentTitle(xhbXmlDocumentDao, jsonObject.getLanguage());
            xhbXmlDocumentDao = refreshDocument(xhbXmlDocumentDao);
            // Populate the Webpage name
            jsonObject.setDocumentName(getWebPageDocumentTitle(xhbXmlDocumentDao.getDocumentTitle()));
        } else {
            // Lists are always in English
            jsonObject.setLanguage(Language.ENGLISH);
            // Set the List name
            jsonObject.setDocumentName(xhbXmlDocumentDao.getDocumentTitle());
        }
        
        // Populate shared fields
        jsonObject.setCrestCourtId(xhbCourtDao.getCrestCourtId());
        
        LOG.info("JSON object populated");
        
        return jsonObject;
    }
    
    private boolean checkWebpageAndCreateSatelliteCourtEntries(XhbXmlDocumentDao xhbXmlDocumentDao) {
        // Check if this Webpage record has already been through this process
        if (xhbXmlDocumentDao.getDocumentTitle().contains("(")) {
            // Existing Webpage document - already has a webpage name appended
            LOG.info("Processing webpage document");
            return false;
        }
        
        LOG.info("Processing webpage document title and satellite courts");
        
        // New Webpage document - Check if there are satellite courts for this court
        Optional<XhbCourtDao> mainCourt = getXhbCourtRepository().findByIdSafe(
            xhbXmlDocumentDao.getCourtId());
        
        if (mainCourt.isPresent()) {
            String mainCourtName = checkCourtNameMappingForWebpages(mainCourt.get());
            for (Map.Entry<String, List<String>> mainCourtWithSatellites : SATELLITE_COURTS.entrySet()) {
                if (mainCourtName.equals(mainCourtWithSatellites.getKey())) {
                    LOG.info("Generating satellite court entries for: {}", xhbXmlDocumentDao.getDocumentTitle());
                    // Create new records for the satellite courts
                    for (String satelliteCourtName : mainCourtWithSatellites.getValue()) {
                        // Create the satellite court Webpage records
                        createSatelliteDocument(xhbXmlDocumentDao, mainCourtName, satelliteCourtName);
                    }
                }
            }
            // Create the main court Webpage document name
            String webpageDocumentTitle = createWebPageDocumentTitle(mainCourtName, "");
            xhbXmlDocumentDao.setDocumentTitle(xhbXmlDocumentDao.getDocumentTitle() 
                + " " + webpageDocumentTitle);
            // Reset status of the main court so it can be re-processed with the document name appended
            xhbXmlDocumentDao.setStatus(NOT_PROCESSED_STATUS);
            updateDocumentStatus(xhbXmlDocumentDao, NOT_PROCESSED_STATUS);
            LOG.info("Webpage document title updated and ready to be processed to be sent: {}",
                xhbXmlDocumentDao.getDocumentTitle());
            return true;
        }
        return false;
    }
    
    private String checkCourtNameMappingForWebpages(XhbCourtDao xhbCourtDao) {
        // Get the court name from the database
        String courtName = xhbCourtDao.getCourtName().toLowerCase();
        // Check if the court name matches any of the names in the mapping, if so return the mapped name
        for (Map.Entry<String, String> courtNameEntry : WEBPAGE_DOCUMENT_COURT_NAMES.entrySet()) {
            if (courtName.equals(courtNameEntry.getKey())) {
                return courtNameEntry.getValue();
            }
        }
        // If there's no mapping then return the original court name in lower case
        return courtName;
    }
    
    private void createSatelliteDocument(XhbXmlDocumentDao mainCourtDocument,
        String mainCourtName, String satelliteCourtName) {
        LOG.info("Creating Satellite Court Document for: {} - Satellite for: {}", 
            satelliteCourtName, mainCourtName);
        // First create the satellite court Webpage document name
        String webpageDocumentTitle = createWebPageDocumentTitle(
            satelliteCourtName, mainCourtName);
        
        // Initialise the satellite document, set its values and save
        XhbXmlDocumentDao satelliteDocument = new XhbXmlDocumentDao();
        
        satelliteDocument.setDateCreated(mainCourtDocument.getDateCreated());
        satelliteDocument.setDocumentTitle(mainCourtDocument.getDocumentTitle() 
            + " " + webpageDocumentTitle);
        satelliteDocument.setXmlDocumentClobId(mainCourtDocument.getXmlDocumentClobId());
        satelliteDocument.setStatus(NOT_PROCESSED_STATUS);
        satelliteDocument.setDocumentType(mainCourtDocument.getDocumentType());
        satelliteDocument.setExpiryDate(null);
        satelliteDocument.setCourtId(mainCourtDocument.getCourtId());
        
        getXhbXmlDocumentRepository().save(satelliteDocument);
    }
    
    private String createWebPageDocumentTitle(String courtName,
        String mainCourtNameIfProcessingSatellite) {
        // Set the initial court name
        String webpageDocumentTitle = "(" + courtName + ")";
        
        // If Satellite court - append the satellite flag for our visibility
        if (!mainCourtNameIfProcessingSatellite.equals("")) {
            webpageDocumentTitle = webpageDocumentTitle 
                + " - Satellite for: " + mainCourtNameIfProcessingSatellite;
        }
        return webpageDocumentTitle;
    }
    
    private void updateWebPageDocumentTitle(XhbXmlDocumentDao xhbXmlDocumentDao,
        Language language) {
        xhbXmlDocumentDao = refreshDocument(xhbXmlDocumentDao);
        String webpageDocumentTitle = getWebPageDocumentTitle(xhbXmlDocumentDao.getDocumentTitle());
        // Check and append the end suffix
        if (language.equals(Language.WELSH)) {
            webpageDocumentTitle = webpageDocumentTitle + "_cy.htm";
        } else {
            webpageDocumentTitle = webpageDocumentTitle + ".htm";
        }
        // Update the document title with the new webpage document title
        xhbXmlDocumentDao.setDocumentTitle(xhbXmlDocumentDao.getDocumentTitle()
            .replaceAll("\\(.*?\\)", "(" + webpageDocumentTitle + ")"));
        // Update the document in the database with the new document title
        getXhbXmlDocumentRepository().update(xhbXmlDocumentDao);
    }
    
    private String getWebPageDocumentTitle(String documentTitle) {
        // Find the webpage document title within the brackets using a regex pattern and return it
        Pattern pattern = Pattern.compile("\\((.*?)\\)");
        Matcher matcher = pattern.matcher(documentTitle);
        
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
    
    private LocalDate getHtmlWebPageDateFromClob(Long clobId, String documentTitle) {
        // Get the html clob
        Optional<XhbClobDao> xhbClobDao = getXhbClobRepository().findByIdSafe(clobId);
        
        if (!xhbClobDao.isEmpty()) {
            Document doc = Jsoup.parse(xhbClobDao.get().getClobData());
            Element dateElement = doc.selectFirst("#content-column p");
            String dateContent = dateElement.text(); // i.e: "Monday 1 January 2026 10:15"
           
            DateTimeFormatter formatter = new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern("EEEE d MMMM yyyy ")
                .appendValue(ChronoField.HOUR_OF_DAY, 1, 2, SignStyle.NOT_NEGATIVE)
                .appendLiteral(':')
                .appendValue(ChronoField.MINUTE_OF_HOUR, 1, 2, SignStyle.NOT_NEGATIVE)
                .toFormatter(Locale.ENGLISH);
            
            boolean isEnglishDoc = false;
            // Check if the date matches any english days of the week
            for (String day : ENGLISH_DAYS_OF_WEEK) {
                if (dateContent.contains(day)) {
                    isEnglishDoc = true;
                }
            }
            
            if (!isEnglishDoc) {
                // Translate the day to english
                for (Map.Entry<String, String> dayEntry : WELSH_DAYS_OF_WEEK.entrySet()) {
                    if (dateContent.contains(dayEntry.getKey())) {
                        dateContent = dateContent.replace(dayEntry.getKey(), dayEntry.getValue());
                        break;
                    }
                }
                // Translate the month to english
                for (Map.Entry<String, String> monthEntry : WELSH_MONTHS.entrySet()) {
                    if (dateContent.contains(monthEntry.getKey())) {
                        dateContent = dateContent.replace(monthEntry.getKey(), monthEntry.getValue());
                        break;
                    }
                }
                // Return the parsed date in UTC
                return LocalDate.parse(dateContent, formatter);
            } else {
                // Return the parsed date in UTC
                return LocalDate.parse(dateContent, formatter);
            }
        }
        // Default to todays date if any above conditions are not met
        return LocalDate.now();
    }
    
    private LocalDate getListDateFromClob(Long clobId, String listType, String dateType) {
        Optional<XhbClobDao> xhbClobDao = getXhbClobRepository().findByIdSafe(clobId);
        
        // Get the list type root node for JSON parsing
        String jsonListRootNode = "";
        switch (listType) {
            case "DL" -> jsonListRootNode = "DailyList";
            case "FL" -> jsonListRootNode = "FirmList";
            case "WL" -> jsonListRootNode = "WarnedList";
            case "AL" -> jsonListRootNode = "WarnedList";
            default -> LOG.debug("Unknown List Type detected");
        }
        
        if (!xhbClobDao.isEmpty()) {
            JSONObject obj = new JSONObject(xhbClobDao.get().getClobData());
            String endDate = obj.getJSONObject(jsonListRootNode)
                                .getJSONObject("ListHeader")
                                .getString(dateType);
            return LocalDate.parse(endDate);
        }
        // Default to todays date if any above conditions are not met
        return LocalDate.now();
    }
    
    private Language getLanguageFromWebPageContent(Long clobId) {
        Optional<XhbClobDao> xhbClobDao = getXhbClobRepository().findByIdSafe(clobId);
        
        if (!xhbClobDao.isEmpty()) {
            Document doc = Jsoup.parse(xhbClobDao.get().getClobData());
            Element dateElement = doc.selectFirst("#content-column h1");
            String dateContent = dateElement.text();
            
            // Checking the language of the "Daily Court Status" header as this is on all web pages
            if (dateContent.contains("Daily Court Status")) {
                return Language.ENGLISH;
            } else {
                return Language.WELSH;
            }
        }
        // Return English by default if the conditions are not met
        return Language.ENGLISH;
    }
    
    private void transformCpXmlWebPageIntoHtml(XhbXmlDocumentDao xhbXmlDocumentDao) 
        throws TransformerException, IOException {
        LOG.info("Transforming CP Webpage into HTML: {} ", xhbXmlDocumentDao.getDocumentTitle());
        // Check if the document is Welsh
        boolean isWelsh = xhbXmlDocumentDao.getDocumentTitle().contains("_cy");
        // Get the XML clob data
        Optional<XhbClobDao> xhbClobDao =
            getXhbClobRepository().findByIdSafe(xhbXmlDocumentDao.getXmlDocumentClobId());
        
        if (xhbClobDao.isPresent()) {
            
            // Get the schema for the HTML transformation
            StringBuilder iwpSchemaPath = new StringBuilder(100);
            iwpSchemaPath.append("config/xml/internet/");
            if (isWelsh) {
                // Welsh transformation
                iwpSchemaPath.append("InternetWebPageTemplate_cy.xsl");
            } else {
                // English transformation
                iwpSchemaPath.append("InternetWebPageTemplate.xsl");
            }
            // Get the resource
            Resource resource = new ClassPathResource(iwpSchemaPath.toString());
            
            try (InputStream inputStream = resource.getInputStream()) {
                StreamSource xslSource = new StreamSource(inputStream);
                xslSource.setSystemId(resource.getURL().toExternalForm());
                Templates templates = TransformerFactory.newInstance().newTemplates(xslSource);
                Transformer transformer = templates.newTransformer();
            
                // Transform the XML to HTML
                Source xmlSource = new StreamSource(new StringReader(xhbClobDao.get().getClobData()));
                StringWriter outWriter = TransformerUtils.transformList(transformer, xmlSource);
                
                // Create the new HTML clob
                XhbClobDao htmlClobDao = new XhbClobDao();
                
                if (isWelsh) {
                    // Translate the HTML into Welsh
                    String welshTranslatedHtml =
                        translateHtmlToWelsh(outWriter.toString());
                    // Save the welsh translated HTML clob data
                    htmlClobDao.setClobData(welshTranslatedHtml);
                    getXhbClobRepository().savePersist(htmlClobDao);
                } else {
                    // Save the english HTML clob data
                    htmlClobDao.setClobData(outWriter.toString());
                    getXhbClobRepository().savePersist(htmlClobDao);
                }
                
                // Re-point the xhb_xml_document to the new HTML clob
                xhbXmlDocumentDao.setXmlDocumentClobId(htmlClobDao.getClobId());
                getXhbXmlDocumentRepository().update(xhbXmlDocumentDao);
                LOG.info("CP Webpage Transformed: {} with clobId: {}", 
                    xhbXmlDocumentDao.getDocumentTitle(), htmlClobDao.getClobId());
            }
        }
    }
    
    private String translateHtmlToWelsh(String htmlData) throws TransformerException, IOException {
        String cyTranslatorXslPath = "config/xml/internet/cy_translator.xsl";
        // Set the xsl source
        Resource resource = new ClassPathResource(cyTranslatorXslPath);
        
        try (InputStream inputStream = resource.getInputStream()) {
            StreamSource xslSource = new StreamSource(inputStream);
            xslSource.setSystemId(resource.getURL().toExternalForm());
            Templates templates = TransformerFactory.newInstance().newTemplates(xslSource);
            Transformer transformer = templates.newTransformer();
            
            // Translate the HTML text nodes to Welsh using the keys in the translations.xml
            Source htmlSource = new StreamSource(new StringReader(htmlData));
            StringWriter outWriter = TransformerUtils.transformList(transformer, htmlSource);
            
            return outWriter.toString();
        }
    }
    
    private XhbXmlDocumentDao createEndpointCopy(XhbXmlDocumentDao origionalDocument) {
        // Create a new document with the same values as the original document
        XhbXmlDocumentDao newDocument = new XhbXmlDocumentDao();
        newDocument.setDateCreated(origionalDocument.getDateCreated());
        newDocument.setDocumentTitle(origionalDocument.getDocumentTitle());
        newDocument.setXmlDocumentClobId(origionalDocument.getXmlDocumentClobId());
        newDocument.setStatus(NOT_PROCESSED_STATUS);
        newDocument.setDocumentType(origionalDocument.getDocumentType());
        newDocument.setExpiryDate(origionalDocument.getExpiryDate());
        newDocument.setCourtId(origionalDocument.getCourtId());
        newDocument.setEndpoint(CATH_AI);
        return newDocument;
    }
    
    private XhbXmlDocumentDao initialiseEndpoint(int cathAiSwitcher, XhbXmlDocumentDao origionalDocument) {
        // First check if the document already has an endpoint set, if so return it as is
        if (origionalDocument.getEndpoint() != null && !origionalDocument.getEndpoint().isEmpty()) {
            return origionalDocument;
        }
        
        switch (cathAiSwitcher) {
            case 0:
                // Set to CaTH only
                origionalDocument.setEndpoint(CATH);
                return getXhbXmlDocumentRepository().update(origionalDocument).get();
            case 1:
                // Set to CaTH AI only
                origionalDocument.setEndpoint(CATH_AI);
                return getXhbXmlDocumentRepository().update(origionalDocument).get();
            case 2:
                // Set to CaTH and update
                origionalDocument.setEndpoint(CATH);
                XhbXmlDocumentDao originalUpdatedDocument =
                    getXhbXmlDocumentRepository().update(origionalDocument).get();
                // Create a duplicate document set to CaTH AI and save
                XhbXmlDocumentDao xmlDocumentDaoEndpointCopy = createEndpointCopy(origionalDocument);
                getXhbXmlDocumentRepository().save(xmlDocumentDaoEndpointCopy);
                // Return the original document to continue processing it
                return originalUpdatedDocument;
            default:
                LOG.error("Invalid CaTH AI Switcher value: {} - No endpoint set", cathAiSwitcher);
                return origionalDocument;
        }
    }
    
    private Integer getCathAiSwitcher() {
        return Integer.parseInt(getXhbConfigPropRepository()
            .findByPropertyNameSafe(CATH_AI_SWITCHER).get(0).getPropertyValue());
    }
    
    private CathOAuth2Helper getCathOAuth2Helper() {
        if (cathOAuth2Helper == null) {
            this.cathOAuth2Helper = new CathOAuth2Helper();
        }
        return cathOAuth2Helper;
    }

    private XhbXmlDocumentRepository getXhbXmlDocumentRepository() {
        if (!RepositoryUtil.isRepositoryActive(xhbXmlDocumentRepository)) {
            xhbXmlDocumentRepository = new XhbXmlDocumentRepository(entityManager);
        }
        return xhbXmlDocumentRepository;
    }

    protected XhbCourtRepository getXhbCourtRepository() {
        if (!RepositoryUtil.isRepositoryActive(xhbCourtRepository)) {
            xhbCourtRepository = new XhbCourtRepository(entityManager);
        }
        return xhbCourtRepository;
    }
    
    private XhbClobRepository getXhbClobRepository() {
        if (!RepositoryUtil.isRepositoryActive(xhbClobRepository)) {
            xhbClobRepository = new XhbClobRepository(entityManager);
        }
        return xhbClobRepository;
    }
    
    private XhbConfigPropRepository getXhbConfigPropRepository() {
        if (!RepositoryUtil.isRepositoryActive(xhbConfigPropRepository)) {
            xhbConfigPropRepository = new XhbConfigPropRepository(entityManager);
        }
        return xhbConfigPropRepository;
    }
}
