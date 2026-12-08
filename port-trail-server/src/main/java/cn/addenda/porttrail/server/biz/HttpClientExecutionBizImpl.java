package cn.addenda.porttrail.server.biz;

import cn.addenda.component.base.datetime.DateUtils;
import cn.addenda.component.base.jackson.util.JacksonUtils;
import cn.addenda.component.transaction.PlatformTransactionHelper;
import cn.addenda.porttrail.common.pojo.FormDataList;
import cn.addenda.porttrail.common.pojo.ServiceRuntimeInfo;
import cn.addenda.porttrail.common.pojo.httpclient.bo.HttpClientRequestBo;
import cn.addenda.porttrail.common.pojo.httpclient.bo.HttpClientResponseBo;
import cn.addenda.porttrail.common.pojo.httpclient.dto.HttpClientRequestDto;
import cn.addenda.porttrail.common.pojo.httpclient.dto.HttpClientResponseDto;
import cn.addenda.porttrail.common.util.CompressUtils;
import cn.addenda.porttrail.common.util.JdkSerializationUtils;
import cn.addenda.porttrail.server.bo.EntryPointSnapshotEntityBo;
import cn.addenda.porttrail.server.bo.httpclient.HttpClientExecutionRequestBo;
import cn.addenda.porttrail.server.bo.httpclient.HttpClientExecutionResponseBo;
import cn.addenda.porttrail.server.curd.HttpClientExecutionRequestEntityCurder;
import cn.addenda.porttrail.server.curd.HttpClientExecutionResponseEntityCurder;
import cn.addenda.porttrail.server.entity.HttpClientExecutionRequestEntity;
import cn.addenda.porttrail.server.entity.HttpClientExecutionResponseEntity;
import cn.addenda.porttrail.server.entity.SignatureCountEntity;
import cn.addenda.porttrail.server.helper.SignatureCountWriter;
import cn.addenda.porttrail.server.helper.SignatureHashHelper;
import cn.addenda.porttrail.server.util.HttpClientCurlUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class HttpClientExecutionBizImpl implements HttpClientExecutionBiz {

  @Autowired
  private PlatformTransactionHelper transactionHelperNew;

  @Autowired
  private HttpClientExecutionRequestEntityCurder httpClientExecutionRequestEntityCurder;

  @Autowired
  private HttpClientExecutionResponseEntityCurder httpClientExecutionResponseEntityCurder;

  @Autowired
  private EntryPointSnapshotEntityBiz entryPointSnapshotEntityBiz;

  @Autowired
  private SignatureCountWriter signatureCountWriter;

  @Override
  public HttpClientExecutionRequestBo handleHttpClientRequest(HttpClientRequestDto httpClientRequestDto) {
    ServiceRuntimeInfo serviceRuntimeInfo = httpClientRequestDto.getServiceRuntimeInfo();
    String signatureHash = SignatureHashHelper.httpClientRequestSignature(
            serviceRuntimeInfo.getSystemCode(), serviceRuntimeInfo.getServiceName(), serviceRuntimeInfo.getEnv(),
            httpClientRequestDto.getClientName(), httpClientRequestDto.getVersion(),
            httpClientRequestDto.getScheme(), httpClientRequestDto.getMethod(),
            httpClientRequestDto.getUri(), httpClientRequestDto.getQueryString());

    HttpClientExecutionRequestBo result = transactionHelperNew.doTransaction(() -> {
      EntryPointSnapshotEntityBo entryPointSnapshotEntityBo = entryPointSnapshotEntityBiz.insert(httpClientRequestDto.getEntryPointSnapshot());

      HttpClientExecutionRequestEntity param = HttpClientExecutionRequestEntity.ofParam();
      param.setSignatureHash(signatureHash);
      param.setSystemCode(serviceRuntimeInfo.getSystemCode());
      param.setServiceName(serviceRuntimeInfo.getServiceName());
      param.setImageName(serviceRuntimeInfo.getImageName());
      param.setEnv(serviceRuntimeInfo.getEnv());
      param.setInstanceId(serviceRuntimeInfo.getInstanceId());
      param.setExecutionId(httpClientRequestDto.getExecutionId());
      param.setClientName(httpClientRequestDto.getClientName());
      param.setVersion(httpClientRequestDto.getVersion());
      param.setScheme(httpClientRequestDto.getScheme());
      param.setMethod(httpClientRequestDto.getMethod());
      param.setUri(httpClientRequestDto.getUri());
      param.setQueryString(httpClientRequestDto.getQueryString());
      param.setContentType(httpClientRequestDto.getContentType());
      param.setCharsetEncoding(httpClientRequestDto.getCharsetEncoding());
      param.setDateTime(DateUtils.timestampToLocalDateTime(httpClientRequestDto.getDatetime()));
      param.setContentLength(httpClientRequestDto.getContentLength());
      param.setLocale(JacksonUtils.toStr(httpClientRequestDto.getLocale()));
      param.setHeaders(JacksonUtils.toStr(httpClientRequestDto.getHeaderMap()));
      param.setBody(CompressUtils.compress(JdkSerializationUtils.serialize(httpClientRequestDto.getBody())));

      HttpClientRequestBo httpClientRequestBo = new HttpClientRequestBo(httpClientRequestDto);
      if (httpClientRequestBo.getBody() instanceof String) {
        param.setBodyText((String) httpClientRequestBo.getBody());
      }
      if (httpClientRequestBo.getBody() instanceof FormDataList) {
        param.setBodyText(JacksonUtils.toStr(httpClientRequestBo.getBody()));
      }
      param.setCurl(HttpClientCurlUtils.toCurl(httpClientRequestBo));
      param.setEntryPointSnapshotId(entryPointSnapshotEntityBo.getId());

      httpClientExecutionRequestEntityCurder.insert(param);

      HttpClientExecutionRequestBo httpClientExecutionRequestBo = new HttpClientExecutionRequestBo(param);
      httpClientExecutionRequestBo.setEntryPointSnapshotEntityBo(entryPointSnapshotEntityBo);

      return httpClientExecutionRequestBo;
    });

    // DB 提交成功之后才累加计数；Redis 不可用时最多低估（数据多留，不会被多删）
    signatureCountWriter.addDelta(SignatureCountEntity.HTTP_CLIENT_EXECUTION, signatureHash, 1);
    return result;
  }

  @Override
  public HttpClientExecutionResponseBo handleHttpClientResponse(HttpClientResponseDto httpClientResponseDto) {
    return transactionHelperNew.doTransaction(() -> {
      EntryPointSnapshotEntityBo entryPointSnapshotEntityBo = entryPointSnapshotEntityBiz.insert(httpClientResponseDto.getEntryPointSnapshot());

      ServiceRuntimeInfo serviceRuntimeInfo = httpClientResponseDto.getServiceRuntimeInfo();

      HttpClientExecutionResponseEntity param = HttpClientExecutionResponseEntity.ofParam();
      param.setSystemCode(serviceRuntimeInfo.getSystemCode());
      param.setServiceName(serviceRuntimeInfo.getServiceName());
      param.setImageName(serviceRuntimeInfo.getImageName());
      param.setEnv(serviceRuntimeInfo.getEnv());
      param.setInstanceId(serviceRuntimeInfo.getInstanceId());
      param.setExecutionId(httpClientResponseDto.getExecutionId());
      param.setClientName(httpClientResponseDto.getClientName());
      param.setContentType(httpClientResponseDto.getContentType());
      param.setCharsetEncoding(httpClientResponseDto.getCharsetEncoding());
      param.setDateTime(DateUtils.timestampToLocalDateTime(httpClientResponseDto.getDatetime()));
      param.setContentLength(httpClientResponseDto.getContentLength());
      param.setLocale(JacksonUtils.toStr(httpClientResponseDto.getLocale()));
      param.setStatus(httpClientResponseDto.getStatus());
      param.setHeaders(JacksonUtils.toStr(httpClientResponseDto.getHeaderMap()));
      param.setBody(CompressUtils.compress(JdkSerializationUtils.serialize(httpClientResponseDto.getBody())));

      HttpClientResponseBo httpClientResponseBo = new HttpClientResponseBo(httpClientResponseDto);
      if (httpClientResponseBo.getBody() instanceof String) {
        param.setBodyText((String) httpClientResponseBo.getBody());
      }
      param.setEntryPointSnapshotId(entryPointSnapshotEntityBo.getId());

      httpClientExecutionResponseEntityCurder.insert(param);

      HttpClientExecutionResponseBo httpClientExecutionResponseBo = new HttpClientExecutionResponseBo(param);
      httpClientExecutionResponseBo.setEntryPointSnapshotEntityBo(entryPointSnapshotEntityBo);

      return httpClientExecutionResponseBo;
    });

  }
}
