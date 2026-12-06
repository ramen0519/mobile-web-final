# rag_docs 폴더의 문서를 잘라서 임베딩한 뒤 rag_index.json에 저장 (문서를 바꿨을 때 한 번 실행)
# 실행: Service_System 폴더에서 python rag_build.py (환경변수 OPENAI_API_KEY 필요)
import os
from pypdf import PdfReader
from langchain_core.documents import Document
from langchain_core.vectorstores import InMemoryVectorStore
from langchain_openai import OpenAIEmbeddings
from langchain_text_splitters import RecursiveCharacterTextSplitter

text_splitter = RecursiveCharacterTextSplitter(
    chunk_size=1500,
    chunk_overlap=200,
)

docs = []
for name in sorted(os.listdir('./rag_docs')):
    path = os.path.join('./rag_docs', name)
    if name.endswith('.pdf'):
        reader = PdfReader(path)
        for i, page in enumerate(reader.pages):
            text = page.extract_text()
            if text.strip():
                docs.append(Document(page_content=text, metadata={'source': name, 'page': i + 1}))
    elif name.endswith('.txt'):
        with open(path, encoding='utf-8') as file:
            docs.append(Document(page_content=file.read(), metadata={'source': name}))

document_list = text_splitter.split_documents(docs)
print('문서', len(docs), '조각', len(document_list))

embedding = OpenAIEmbeddings(model='text-embedding-3-large')
database = InMemoryVectorStore.from_documents(document_list, embedding)
database.dump('./rag_index.json')
print('저장 완료')
